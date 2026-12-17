package com.thiagoaio.api.similarity

import org.junit.jupiter.api.Test

import static org.junit.jupiter.api.Assertions.*

class SimilarityCalculatorTests {

    @Test
    void textosIguaisSao100PorCento() {
        var result = SimilarityCalculator.calculate(['Um texto qualquer de teste aqui', 'um TEXTO qualquer, de teste aqui!'], ['A', 'B'], 4)
        assertEquals(100d, result.pairs[0].similarity)
    }

    @Test
    void textosDiferentesSaoZero() {
        var result = SimilarityCalculator.calculate(['gato preto pulou o muro alto', 'carro azul andou pela estrada longa'], ['A', 'B'], 4)
        assertEquals(0d, result.pairs[0].similarity)
        assertTrue(result.pairs[0].matches.isEmpty())
    }

    @Test
    void ignoraAcentoEDevolveOffsetsDoTextoOriginal() {
        String a = 'Intro. A fotossíntese é o processo das plantas. Fim.'
        String b = 'a fotossintese e o processo das plantas'
        var match = SimilarityCalculator.calculate([a, b], ['A', 'B'], 4).pairs[0].matches[0]
        assertEquals(7, match.words)
        assertEquals('A fotossíntese é o processo das plantas', a.substring(match.a.start as int, match.a.end as int))
    }

    @Test
    void agrupaTrechoPresenteEmTresTextos() {
        String trecho = 'esse trecho aparece em todos os textos'
        var result = SimilarityCalculator.calculate(["inicio ${trecho} fim".toString(), "outro ${trecho}".toString(), "${trecho} final".toString()], ['A', 'B', 'C'], 4)
        assertEquals([0, 1, 2], result.sharedPassages[0].texts)
        assertEquals(3, result.sharedPassages[0].occurrences.size())
    }



    @Test
    void toleraPequenasEdicoesDentroDoTrecho() {
        String a = 'o relatório anual da empresa foi entregue ao cliente ontem pela equipe de vendas'
        String b = 'o relatório anual da empresa foi enviado ao cliente ontem pela equipe de vendas'
        var semTolerancia = SimilarityCalculator.calculate([a, b], ['A', 'B'], 4, 0).pairs[0]
        var comTolerancia = SimilarityCalculator.calculate([a, b], ['A', 'B'], 4, 2).pairs[0]
        assertEquals(2, semTolerancia.matches.size())
        assertEquals(1, comTolerancia.matches.size())
        // a tolerância junta o trecho, mas as palavras diferentes não contam como iguais
        assertEquals(semTolerancia.similarity, comTolerancia.similarity)
        assertTrue((comTolerancia.similarity as double) < 100d)
    }

    @Test
    void singularEPluralContamComoIguais() {
        var pair = SimilarityCalculator.calculate(
                ['as decisões dos autores nos processos', 'a decisão do autor no processo'], ['A', 'B'], 4).pairs[0]
        assertEquals(100d, pair.similarity)
    }

}
