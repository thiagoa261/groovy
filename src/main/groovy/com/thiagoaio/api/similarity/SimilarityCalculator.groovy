package com.thiagoaio.api.similarity

import groovy.transform.CompileStatic

import java.text.Normalizer
import java.util.regex.Matcher
import java.util.regex.Pattern

/**
 * Cálculo de similaridade entre textos (puramente lógico, sem IA).
 *
 * 1. Tokeniza cada texto em palavras normalizadas (minúsculas, sem acento, no singular),
 *    guardando a posição (offset) de cada palavra no texto original.
 * 2. Para cada par encontra os trechos em comum: sequências de pelo menos `minWords`
 *    palavras iguais e consecutivas. Trechos separados por até `maxGap` palavras diferentes
 *    (pequenas edições) são unidos em um só trecho para exibição, mas as palavras diferentes
 *    não contam na porcentagem.
 * 3. Métricas por par:
 *    - similarity: % do conteúdo dos dois textos dentro de trechos em comum
 *    - coverageA / coverageB: % de cada texto coberto por trechos em comum com o outro
 *    - vocabulary: similaridade de cosseno do vocabulário (ignora ordem e stopwords)
 * 4. Com mais de 2 textos, agrupa os trechos iguais que aparecem em vários textos.
 */
@CompileStatic
class SimilarityCalculator {

    private static final Pattern WORD = Pattern.compile(/[\p{L}\p{N}][\p{L}\p{N}\p{M}]*/)
    private static final Pattern MARKS = Pattern.compile(/\p{M}+/)
    private static final int MAX_SHARED_PASSAGES = 200

    // palavras muito comuns: ignoradas no cálculo de vocabulário e na redução ao singular
    private static final Set<String> STOPWORDS = ([
            'a', 'o', 'as', 'os', 'um', 'uma', 'uns', 'umas', 'de', 'do', 'da', 'dos', 'das', 'em', 'no', 'na',
            'nos', 'nas', 'por', 'pelo', 'pela', 'pelos', 'pelas', 'para', 'com', 'sem', 'e', 'ou', 'que', 'se',
            'ao', 'aos', 'como', 'mas', 'mais', 'menos', 'muito', 'ja', 'nao', 'sim', 'ele', 'ela', 'eles', 'elas',
            'isso', 'isto', 'esse', 'essa', 'este', 'esta', 'seu', 'sua', 'seus', 'suas', 'foi', 'ser', 'sao', 'tem',
            'ha', 'era', 'entre', 'sobre', 'quando', 'tambem', 'so', 'lhe', 'lhes', 'apos', 'ate', 'qual', 'quais',
            'cujo', 'cuja', 'onde', 'pois', 'assim', 'bem', 'todo', 'toda', 'todos', 'todas', 'mesmo', 'mesma',
            'nesse', 'nessa', 'neste', 'nesta', 'desse', 'dessa', 'deste', 'desta', 'aquele', 'aquela'
    ] as Set<String>).asImmutable()

    // artigos e contrações no plural (curtos demais para a regra geral de singular)
    private static final Map<String, String> SHORT_PLURALS = ([
            as: 'a', os: 'o', uns: 'um', umas: 'uma', dos: 'do', das: 'da', nos: 'no', nas: 'na',
            aos: 'ao', pelos: 'pelo', pelas: 'pela', seus: 'seu', suas: 'sua', eles: 'ele', elas: 'ela',
    ] as Map<String, String>).asImmutable()

    static class Token {
        String word
        int start
        int end
    }

    static class Match {
        int a        // índice da primeira palavra no texto A
        int b        // índice da primeira palavra no texto B
        int lengthA  // palavras cobertas em A (inclui lacunas toleradas)
        int lengthB  // palavras cobertas em B (inclui lacunas toleradas)
        // partes realmente iguais [inícioA, inícioB, tamanho]; as lacunas entre elas não contam na %
        List<int[]> parts = []
    }

    static Map<String, Object> calculate(List<String> texts, List<String> labels, int minWords, int maxGap = 2) {
        List<List<Token>> tokens = texts.collect { String t -> tokenize(t) }
        int n = texts.size()

        // marca, por texto, quais palavras estão em algum trecho compartilhado com qualquer outro texto
        List<boolean[]> shared = tokens.collect { List<Token> t -> new boolean[t.size()] }
        Map<String, Map<String, Object>> passages = new LinkedHashMap<>()
        List<Map<String, Object>> pairs = []

        for (int i = 0; i < n; i++) {
            for (int j = i + 1; j < n; j++) {
                List<Token> a = tokens[i]
                List<Token> b = tokens[j]
                List<Match> matches = findMatches(a, b, minWords, maxGap)

                boolean[] coveredA = new boolean[a.size()]
                boolean[] coveredB = new boolean[b.size()]
                List<Map<String, Object>> matchList = []

                for (Match m : matches) {
                    for (int[] part : m.parts) {
                        markRange(coveredA, part[0], part[2])
                        markRange(coveredB, part[1], part[2])
                        markRange(shared[i], part[0], part[2])
                        markRange(shared[j], part[1], part[2])
                    }

                    Map<String, Object> spanA = span(a, m.a, m.lengthA)
                    Map<String, Object> spanB = span(b, m.b, m.lengthB)
                    matchList << ([
                            words  : m.parts.sum { int[] part -> part[2] },
                            excerpt: texts[i].substring(spanA.start as int, spanA.end as int),
                            a      : spanA,
                            b      : spanB,
                    ] as Map<String, Object>)

                    registerPassage(passages, a, m.a, m.lengthA, texts[i], i, spanA, j, spanB)
                }

                int countA = count(coveredA)
                int countB = count(coveredB)

                pairs << ([
                        a         : i,
                        b         : j,
                        similarity: percent(countA + countB, a.size() + b.size()),
                        coverageA : percent(countA, a.size()),
                        coverageB : percent(countB, b.size()),
                        vocabulary: round(cosine(a, b) * 100),
                        matches   : matchList,
                ] as Map<String, Object>)
            }
        }

        List<Map<String, Object>> textSummaries = []
        for (int i = 0; i < n; i++) {
            Map<String, Object> best = pairs
                    .findAll { Map<String, Object> p -> p.a == i || p.b == i }
                    .max { Map<String, Object> p -> p.similarity as double }
            textSummaries << ([
                    index         : i,
                    label         : labels[i],
                    words         : tokens[i].size(),
                    sharedCoverage: percent(count(shared[i]), tokens[i].size()),
                    mostSimilarTo : best == null ? null : (best.a == i ? best.b : best.a),
                    mostSimilarPct: best?.similarity,
            ] as Map<String, Object>)
        }

        Map<String, Object> top = pairs.max { Map<String, Object> p -> p.similarity as double }
        double avg = pairs.isEmpty() ? 0d : (pairs.sum { Map<String, Object> p -> p.similarity as double } as double) / pairs.size()

        List<Map<String, Object>> sharedPassages = passages.values()
                .findAll { Map<String, Object> p -> (p.texts as Set).size() >= 2 }
                .collect { Map<String, Object> p ->
                    ([
                            words      : p.words,
                            excerpt    : p.excerpt,
                            texts      : (p.texts as Set<Integer>).sort(),
                            occurrences: (p.occurrences as Map<String, Map<String, Object>>).values().toList(),
                    ] as Map<String, Object>)
                }
                .sort { Map<String, Object> x, Map<String, Object> y ->
                    ((y.texts as List).size() <=> (x.texts as List).size()) ?: ((y.words as int) <=> (x.words as int))
                }
                .take(MAX_SHARED_PASSAGES)

        return [
                minWords      : minWords,
                maxGap        : maxGap,
                summary       : [
                        texts            : n,
                        averageSimilarity: round(avg),
                        mostSimilarPair  : top == null ? null : [a: top.a, b: top.b, similarity: top.similarity],
                ],
                texts         : textSummaries,
                pairs         : pairs,
                sharedPassages: sharedPassages,
        ] as Map<String, Object>
    }

    static List<Token> tokenize(String text) {
        List<Token> tokens = []
        Matcher m = WORD.matcher(text)
        while (m.find()) {
            tokens << new Token(word: singular(normalize(m.group())), start: m.start(), end: m.end())
        }
        return tokens
    }

    static String normalize(String word) {
        String decomposed = Normalizer.normalize(word, Normalizer.Form.NFD)
        return MARKS.matcher(decomposed).replaceAll('').toLowerCase(Locale.ROOT)
    }

    /**
     * Redução simples ao singular (baseada na etapa de plural do algoritmo RSLP).
     * Não precisa ser perfeita: o importante é que singular e plural cheguem na mesma forma.
     */
    static String singular(String w) {
        String shortPlural = SHORT_PLURALS.get(w)
        if (shortPlural != null) return shortPlural
        if (w.length() <= 3 || !w.endsWith('s') || STOPWORDS.contains(w) || Character.isDigit(w.charAt(0))) return w
        if (w.endsWith('ns')) return w[0..-3] + 'm'                    // homens -> homem
        if (w.endsWith('oes') || w.endsWith('aes')) return w[0..-4] + 'ao' // decisoes -> decisao
        if (w.endsWith('ais') && w.length() > 4) return w[0..-3] + 'l'  // materiais -> material
        if (w.endsWith('eis') && w.length() > 4) return w[0..-3] + 'l'  // papeis -> papel
        if (w.endsWith('res') && w.length() > 4) return w[0..-3]        // autores -> autor
        if (w.endsWith('ss') || w.endsWith('us') || w.endsWith('is')) return w
        return w[0..-2]                                                 // processos -> processo
    }

    /**
     * Encontra trechos em comum de no mínimo `minWords` palavras.
     * Indexa todos os n-gramas de B; percorre A e, a cada n-grama encontrado em B,
     * estende o trecho enquanto as palavras continuarem iguais e fica com o maior.
     * Depois une trechos vizinhos separados por até `maxGap` palavras diferentes.
     */
    static List<Match> findMatches(List<Token> a, List<Token> b, int minWords, int maxGap = 0) {
        List<Match> matches = []
        if (a.size() < minWords || b.size() < minWords) return matches

        Map<String, List<Integer>> index = new HashMap<>()
        for (int j = 0; j + minWords <= b.size(); j++) {
            String k = key(b, j, minWords)
            List<Integer> positions = index.get(k)
            if (positions == null) {
                positions = new ArrayList<Integer>()
                index.put(k, positions)
            }
            positions.add(j)
        }

        int i = 0
        while (i + minWords <= a.size()) {
            List<Integer> candidates = index.get(key(a, i, minWords))
            int bestLen = 0
            int bestJ = -1

            if (candidates != null) {
                for (Integer j : candidates) {
                    int len = minWords
                    while (i + len < a.size() && j + len < b.size() && a[i + len].word == b[j + len].word) len++
                    if (len > bestLen) {
                        bestLen = len
                        bestJ = j
                    }
                }
            }

            if (bestLen > 0) {
                matches << new Match(a: i, b: bestJ, lengthA: bestLen, lengthB: bestLen, parts: [[i, bestJ, bestLen] as int[]])
                i += bestLen
            } else {
                i++
            }
        }
        return mergeNearby(matches, maxGap)
    }

    private static List<Match> mergeNearby(List<Match> matches, int maxGap) {
        if (maxGap <= 0 || matches.size() < 2) return matches

        List<Match> merged = [matches[0]]
        for (int k = 1; k < matches.size(); k++) {
            Match last = merged[-1]
            Match next = matches[k]
            int gapA = next.a - (last.a + last.lengthA)
            int gapB = next.b - (last.b + last.lengthB)

            if (gapA >= 0 && gapB >= 0 && gapA <= maxGap && gapB <= maxGap) {
                last.lengthA = next.a + next.lengthA - last.a
                last.lengthB = next.b + next.lengthB - last.b
                last.parts.addAll(next.parts)
            } else {
                merged << next
            }
        }
        return merged
    }

    static double cosine(List<Token> a, List<Token> b) {
        Map<String, Integer> fa = frequencies(a)
        Map<String, Integer> fb = frequencies(b)
        if (fa.isEmpty() || fb.isEmpty()) return 0d

        double dot = 0d
        fa.each { String w, Integer c ->
            Integer other = fb.get(w)
            if (other != null) dot += c * other
        }
        double normA = Math.sqrt(fa.values().sum { Integer c -> c * c } as double)
        double normB = Math.sqrt(fb.values().sum { Integer c -> c * c } as double)
        return dot / (normA * normB)
    }

    private static Map<String, Integer> frequencies(List<Token> tokens) {
        Map<String, Integer> freq = new HashMap<>()
        for (Token t : tokens) {
            if (STOPWORDS.contains(t.word)) continue
            freq.put(t.word, (freq.get(t.word) ?: 0) + 1)
        }
        return freq
    }

    private static void registerPassage(
            Map<String, Map<String, Object>> passages,
            List<Token> tokens, int start, int length, String originalText,
            int textA, Map<String, Object> spanA, int textB, Map<String, Object> spanB
    ) {
        String k = key(tokens, start, length)
        Map<String, Object> passage = passages.get(k)
        if (passage == null) {
            passage = [
                    words      : length,
                    excerpt    : originalText.substring(spanA.start as int, spanA.end as int),
                    texts      : new TreeSet<Integer>(),
                    occurrences: new LinkedHashMap<String, Map<String, Object>>(),
            ] as Map<String, Object>
            passages.put(k, passage)
        }
        Set<Integer> texts = passage.texts as Set<Integer>
        Map<String, Map<String, Object>> occurrences = passage.occurrences as Map<String, Map<String, Object>>
        texts << textA << textB
        occurrences.putIfAbsent("${textA}:${spanA.start}".toString(), [text: textA, start: spanA.start, end: spanA.end] as Map<String, Object>)
        occurrences.putIfAbsent("${textB}:${spanB.start}".toString(), [text: textB, start: spanB.start, end: spanB.end] as Map<String, Object>)
    }

    private static String key(List<Token> tokens, int start, int length) {
        StringBuilder sb = new StringBuilder()
        for (int k = start; k < start + length; k++) {
            if (k > start) sb.append(' ')
            sb.append(tokens[k].word)
        }
        return sb.toString()
    }

    private static Map<String, Object> span(List<Token> tokens, int start, int length) {
        return [start: tokens[start].start, end: tokens[start + length - 1].end] as Map<String, Object>
    }

    private static void markRange(boolean[] arr, int start, int length) {
        for (int k = start; k < start + length; k++) arr[k] = true
    }

    private static int count(boolean[] arr) {
        int c = 0
        for (boolean v : arr) if (v) c++
        return c
    }

    private static double percent(int part, int total) {
        return total == 0 ? 0d : round(part * 100d / total)
    }

    private static double round(double value) {
        return Math.round(value * 100d) / 100d
    }
}
