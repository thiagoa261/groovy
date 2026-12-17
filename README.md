# API de Similaridade de Textos

API REST que recebe textos e indica **o quanto eles são similares** e **quais trechos têm em comum**. Ela funciona com 2 ou mais textos.

O cálculo é feito por comparação de palavras e roda de forma assíncrona: a requisição entra numa fila no PostgreSQL e um worker processa em segundo plano.

**Stack:** Groovy · Spring Boot 4 · PostgreSQL · Flyway · JWT

---

## Como rodar

Pré-requisitos: **JDK 25** e **Docker**.

```bash
# 1. sobe o PostgreSQL
docker compose -f dev/docker-compose.yml up -d

# 2. sobe a API (as migrations rodam automaticamente)
./gradlew bootRun
```

A API sobe em `http://localhost:4001`. Na primeira execução é criado um usuário administrador com os dados de `admin.*` do [application.properties](src/main/resources/application.properties).

Testes:

```bash
./gradlew test
```

---

## Autenticação

Todas as rotas exigem token, exceto `GET /ok` e `POST /auth/login`. Envie o token no header `Authorization` **sem** o prefixo `Bearer`:

```
Authorization: eyJhbGciOiJIUzI1NiJ9...
```

| Status | Quando |
|---|---|
| `400` | Token não enviado |
| `401` | Token inválido, expirado ou de usuário inativo |
| `403` | Rota exclusiva de administrador |

---

## Rotas

### `GET /ok`
Verifica se a API está no ar. Rota pública.

**Resposta `200`**
```
API online!
```

---

### `POST /auth/login`
Rota pública. Só usuários ativos conseguem logar.

**Payload**
```json
{
  "email": "adm@adm.com",
  "password": "123"
}
```

**Resposta `200`**
```json
{
  "token": "eyJhbGciOiJIUzI1NiJ9..."
}
```

**Erros:** `401` com `Credenciais inválidas.` ou `Usuário inativo.`

---

### `POST /users`
Cria um usuário. **Somente administrador.**

**Payload**
```json
{
  "name": "Maria",
  "email": "maria@email.com",
  "password": "senha123",
  "active": true
}
```

`active` é opcional. Se não for enviado, o usuário nasce **inativo** e pode ser ativado depois com `PATCH /users/status`.

**Resposta `201`**
```json
{
  "id": "3f1c2a9e-5b7d-4c1e-9a2b-8d6f0e4c7a11",
  "name": "Maria",
  "email": "maria@email.com",
  "active": true,
  "admin": false
}
```

**Erros:** `400` com `Usuário já existe.` ou erro de validação.

---

### `PATCH /users/status`
Ativa ou desativa um usuário. **Somente administrador.**

**Payload**
```json
{
  "id": "3f1c2a9e-5b7d-4c1e-9a2b-8d6f0e4c7a11",
  "active": true
}
```

**Resposta `200`:** o usuário atualizado, no mesmo formato de `POST /users`.

**Erros:** `404` com `Usuário não encontrado.`, ou `400` se o usuário já estiver no status pedido.

---

### `POST /similarity`
Envia os textos para análise. O cálculo é assíncrono: a resposta traz o `id` para consultar o resultado depois.

**Payload**
```json
{
  "texts": [
    { "label": "Original", "content": "A fotossíntese é o processo pelo qual as plantas convertem a luz do sol em energia química. Esse processo acontece nos cloroplastos." },
    { "label": "Cópia",    "content": "Como sabemos, a fotossintese é o processo pelo qual as plantas convertem a luz do Sol em energia química! Ela é essencial para a vida." },
    { "label": "Outro",    "content": "O ciclo da água descreve a circulação da água no planeta. Esse processo acontece nos cloroplastos, segundo alguns alunos." }
  ],
  "minWords": 4,
  "maxGap": 2
}
```

| Campo | Obrigatório | Regra | Descrição |
|---|---|---|---|
| `texts` | sim | 2 a 10 itens | Textos a comparar |
| `texts[].content` | sim | até 100.000 caracteres | Conteúdo do texto |
| `texts[].label` | não | até 255 caracteres | Nome para identificar o texto. Se omitido, vira `Texto 1`, `Texto 2`... |
| `minWords` | não | 2 a 50, padrão `4` | Quantas palavras iguais e seguidas formam um trecho em comum |
| `maxGap` | não | 0 a 5, padrão `2` | Quantas palavras diferentes são toleradas dentro de um trecho. `0` desliga a tolerância |

**Resposta `202`**
```json
{
  "id": "d4040b7c-72b2-489e-8f81-f4f2524ec484",
  "status": "PENDING"
}
```

---

### `GET /similarity/{id}`
Consulta uma análise. O usuário comum só vê as próprias análises; a de outro usuário devolve `404`. O **administrador** vê a de qualquer usuário.

O `status` passa por `PENDING` → `PROCESSING` → `DONE` (ou `FAILED`). Consulte de tempos em tempos (por exemplo, a cada 1–2 segundos) até chegar em `DONE` ou `FAILED`. Enquanto não terminar, `result` vem `null`.

**Resposta `200`** (resumida)
```json
{
  "id": "d4040b7c-72b2-489e-8f81-f4f2524ec484",
  "userId": "5ae0ed31-62cf-419a-82b3-9c0186728152",
  "status": "DONE",
  "minWords": 4,
  "maxGap": 2,
  "createdAt": "2026-12-17T13:37:21.640047",
  "startedAt": "2026-12-17T13:37:22.329666",
  "finishedAt": "2026-12-17T13:37:22.505799",
  "error": null,
  "texts": [
    { "index": 0, "label": "Original", "content": "A fotossíntese é o processo..." },
    { "index": 1, "label": "Cópia",    "content": "Como sabemos, a fotossintese..." },
    { "index": 2, "label": "Outro",    "content": "O ciclo da água descreve..." }
  ],
  "result": {
    "minWords": 4,
    "maxGap": 2,
    "summary": {
      "texts": 3,
      "averageSimilarity": 32.24,
      "mostSimilarPair": { "a": 0, "b": 1, "similarity": 72.34 }
    },
    "texts": [
      { "index": 0, "label": "Original", "words": 22, "sharedCoverage": 100.0, "mostSimilarTo": 1, "mostSimilarPct": 72.34 },
      { "index": 1, "label": "Cópia",    "words": 25, "sharedCoverage": 68.0,  "mostSimilarTo": 0, "mostSimilarPct": 72.34 },
      { "index": 2, "label": "Outro",    "words": 19, "sharedCoverage": 26.32, "mostSimilarTo": 0, "mostSimilarPct": 24.39 }
    ],
    "pairs": [
      {
        "a": 0,
        "b": 1,
        "similarity": 72.34,
        "coverageA": 77.27,
        "coverageB": 68.0,
        "vocabulary": 75.26,
        "matches": [
          {
            "words": 17,
            "excerpt": "A fotossíntese é o processo pelo qual as plantas convertem a luz do sol em energia química",
            "a": { "start": 0,  "end": 90 },
            "b": { "start": 14, "end": 104 }
          }
        ]
      },
      {
        "a": 0,
        "b": 2,
        "similarity": 24.39,
        "coverageA": 22.73,
        "coverageB": 26.32,
        "vocabulary": 29.65,
        "matches": [
          {
            "words": 5,
            "excerpt": "Esse processo acontece nos cloroplastos",
            "a": { "start": 92, "end": 131 },
            "b": { "start": 58, "end": 97 }
          }
        ]
      },
      { "a": 1, "b": 2, "similarity": 0.0, "coverageA": 0.0, "coverageB": 0.0, "vocabulary": 8.06, "matches": [] }
    ],
    "sharedPassages": [
      {
        "words": 17,
        "excerpt": "A fotossíntese é o processo pelo qual as plantas convertem a luz do sol em energia química",
        "texts": [0, 1],
        "occurrences": [
          { "text": 0, "start": 0,  "end": 90 },
          { "text": 1, "start": 14, "end": 104 }
        ]
      },
      {
        "words": 5,
        "excerpt": "Esse processo acontece nos cloroplastos",
        "texts": [0, 2],
        "occurrences": [
          { "text": 0, "start": 92, "end": 131 },
          { "text": 2, "start": 58, "end": 97 }
        ]
      }
    ]
  }
}
```

**Erros:** `404` com `Análise não encontrada.`

---

### `GET /similarity?page=0&size=20`
Lista análises, da mais recente para a mais antiga, sem os textos nem o resultado.

- **Usuário comum:** lista só as próprias análises.
- **Administrador:** lista as análises de todos os usuários, ou de um só com `?userId=`.

| Parâmetro | Padrão | Regra |
|---|---|---|
| `page` | `0` | ≥ 0 |
| `size` | `20` | 1 a 100 |
| `userId` | — | Filtra por dono. Para usuário comum, só aceita o próprio id; outro id devolve `403` |

**Resposta `200`**
```json
{
  "content": [
    {
      "id": "d4040b7c-72b2-489e-8f81-f4f2524ec484",
      "userId": "5ae0ed31-62cf-419a-82b3-9c0186728152",
      "status": "DONE",
      "minWords": 4,
      "maxGap": 2,
      "createdAt": "2026-12-17T13:37:21.640047",
      "startedAt": "2026-12-17T13:37:22.329666",
      "finishedAt": "2026-12-17T13:37:22.505799"
    }
  ],
  "page": 0,
  "size": 20,
  "totalElements": 1,
  "totalPages": 1
}
```

---

## Como ler o resultado

Os textos são referenciados pelo **índice** (`0`, `1`, `2`...) na ordem em que foram enviados.

### Por par de textos (`pairs`)
| Campo | Significado |
|---|---|
| `similarity` | % do conteúdo dos dois textos que está em trechos em comum. **É a porcentagem principal.** |
| `coverageA` / `coverageB` | % de cada texto coberto por trechos em comum com o outro. Útil quando um texto curto está contido num longo: um lado dá 100%, o outro pouco. |
| `vocabulary` | Similaridade das palavras usadas, ignorando a ordem e palavras comuns ("de", "que"...). Indica textos sobre o mesmo assunto mesmo sem trechos copiados. |
| `matches` | Os trechos em comum. `a` e `b` são as posições (`start` inclusivo, `end` exclusivo) no `content` original de cada texto, prontas para destacar o trecho. `words` conta só as palavras iguais. |

### Por texto (`texts`)
| Campo | Significado |
|---|---|
| `words` | Quantidade de palavras do texto |
| `sharedCoverage` | % do texto que aparece em **qualquer** outro texto |
| `mostSimilarTo` / `mostSimilarPct` | Índice do texto mais parecido e a similaridade com ele |

### Entre todos os textos
- `summary.averageSimilarity`: média da `similarity` de todos os pares.
- `summary.mostSimilarPair`: o par mais parecido.
- `sharedPassages`: trechos agrupados, indicando em quais textos cada um aparece (até 200, ordenados pelos que aparecem em mais textos).

### Como a comparação funciona
1. Os textos são quebrados em palavras: minúsculas, sem acento, no singular e sem pontuação. "Relatórios Anuais" e "relatório anual" contam como iguais.
2. Um trecho em comum é uma sequência de pelo menos `minWords` palavras iguais e seguidas.
3. Trechos separados por até `maxGap` palavras diferentes são exibidos como um só, mas as palavras diferentes não contam na porcentagem.

**Limitação:** a comparação é por palavras. Paráfrases e sinônimos ("enviar" × "remeter") não são reconhecidos.

---

## Fila de processamento

A fila é a própria tabela `similarity_jobs` no PostgreSQL. Não há Redis nem RabbitMQ. Um worker busca os jobs pendentes com `FOR UPDATE SKIP LOCKED`, o que permite rodar várias instâncias da API sem que duas processem o mesmo job.

| Propriedade | Padrão | Descrição |
|---|---|---|
| `similarity.worker.delay-ms` | `2000` | Espera entre uma verificação da fila e a próxima |
| `similarity.worker.requeue-delay-ms` | `60000` | Intervalo da verificação de jobs travados |
| `similarity.worker.timeout-minutes` | `10` | Tempo em `PROCESSING` para um job ser considerado travado e voltar para a fila |
| `similarity.worker.max-attempts` | `3` | Tentativas antes de um job travado ser marcado como `FAILED` |
