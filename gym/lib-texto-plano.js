// Ler um treino escrito em texto (Repique). O plano que alguém manda no WhatsApp, anota no bloco
// de notas, recebe em PDF do personal ou copia de um site quase nunca é um arquivo de plano; é
// uma lista de linhas. Este arquivo transforma essas linhas em rotinas e exercícios, sem rede e
// sem nenhuma inteligência remota: o que ele entendeu aparece na tela antes de qualquer coisa ser
// salva (components/ImportarTexto.jsx).
//
// Entende, entre outros:
//   Treino A - Peito                 → o nome de uma rotina
//   - Supino reto 4x10 60kg          → 4 séries de 10 com 60 kg
//   3. Agachamento 3 séries de 12    → 3 séries de 12
//   | Remada curvada | 4x8 | 40 kg | → uma linha de tabela (markdown ou colada de uma planilha)
//   Rosca direta 3x12-15             → a primeira repetição da faixa
import { bpFromName, importId } from './import-csv.js'
import { EXDB } from './exercises-data.js'

const SEM_ACENTO = s => s.normalize('NFD').replace(/[\u0300-\u036f]/g, '')
const limpo = s => SEM_ACENTO(String(s || '').toLowerCase()).replace(/\s+/g, ' ').trim()

const DIAS = /^(segunda|terca|quarta|quinta|sexta|sabado|domingo)(\s*-?\s*feira)?\b/
const PALAVRA_ROTINA = /^(treino|dia|rotina|ficha|workout|day|semana)\b/
const SO_NUMERO = /^[\d\s.,:x×-]+$/

/** Uma linha que não é exercício nem título: traço de tabela, linha de "---" ou lixo de PDF. */
const separador = linha => /^[-=_*·•\s|]+$/.test(linha) || /^\|?[\s:|-]+\|?$/.test(linha)

/** O título da rotina que esta linha anuncia, ou null. */
export function tituloDeRotina(linha) {
  const md = /^#{1,6}\s*(.+?)\s*#*$/.exec(linha)
  if (md) return enfeiteFora(md[1])
  const forte = /^\*\*(.+?)\*\*:?$/.exec(linha)
  if (forte) return enfeiteFora(forte[1])
  const nu = enfeiteFora(linha)
  const chave = limpo(nu)
  if (!chave || SO_NUMERO.test(chave)) return null
  if (DIAS.test(chave) || PALAVRA_ROTINA.test(chave)) {
    // "Treino de peito 4x10" é um exercício esquisito, não um título: título não traz séries.
    if (/\d+\s*[x×]\s*\d+/.test(chave)) return null
    return nu.replace(/:$/, '').trim()
  }
  // "Peito e tríceps:" — termina em dois pontos e não traz números.
  if (/:$/.test(nu) && !/\d/.test(nu)) return nu.replace(/:$/, '').trim()
  return null
}

const enfeiteFora = s => String(s).replace(/^[\s\-*•·–—>#]+/, '').replace(/\*\*/g, '').trim()

const numero = s => {
  const n = Number(String(s).replace(',', '.'))
  return Number.isFinite(n) ? n : null
}

/* O que cada linha de exercício pode dizer. A ordem importa: o que for achado sai da linha antes
   de o resto virar nome, então "4x10" nunca sobra dentro de "Supino reto". */
const SERIES_X_REPS = /(\d{1,2})\s*[x×]\s*(\d{1,3})(?:\s*(?:[-–—]|a|até)\s*(\d{1,3}))?/i
const SERIES_DE = /(\d{1,2})\s*(?:s[ée]ries?|sets?)\s*(?:de|of|x|×)?\s*(\d{1,3})/i
const SO_SERIES = /(\d{1,2})\s*(?:s[ée]ries?|sets?)\b/i
const SO_REPS = /(\d{1,3})\s*(?:reps?|repeti[çc][õo]es|rep)\b/i
const PESO = /(\d{1,4}(?:[.,]\d{1,2})?)\s*(kgs?|lbs?|quilos?)\b/i
const PESO_ARROBA = /@\s*(\d{1,4}(?:[.,]\d{1,2})?)/
const LIGACAO = 'com|de|da|do|por|carga|peso|e|a|o|cada|lado|descanso|rest|kg|kgs|lb|lbs|x'
const LIGACAO_INICIO = new RegExp('^(?:' + LIGACAO + ')\\b\\s*', 'i')
const LIGACAO_FIM = new RegExp('\\s*\\b(?:' + LIGACAO + ')$', 'i')
const TEMPO = /(\d{1,3})\s*(?:s|seg|segundos?|min|minutos?)\b/i

/** Uma linha de exercício, ou null quando ela não parece um exercício. */
export function lerExercicio(bruta) {
  let linha = enfeiteFora(bruta).replace(/^\d{1,2}\s*[).]\s*/, '')
  if (!linha) return null
  // Linha de tabela (markdown ou colada de uma planilha): a primeira célula é o nome.
  if (linha.includes('|')) {
    const celulas = linha.split('|').map(c => c.trim()).filter(Boolean)
    if (!celulas.length) return null
    linha = celulas[0] + ' ' + celulas.slice(1).join(' ')
  } else if (linha.includes('\t') || /;/.test(linha)) {
    linha = linha.split(/[\t;]+/).map(c => c.trim()).filter(Boolean).join(' ')
  }

  let series = null, reps = null, peso = null, resto = linha
  const tira = (re, usa) => {
    const achado = re.exec(resto)
    if (!achado) return
    usa(achado)
    resto = resto.slice(0, achado.index) + ' ' + resto.slice(achado.index + achado[0].length)
  }
  tira(PESO, m => { peso = numero(m[1]) })
  if (peso == null) tira(PESO_ARROBA, m => { peso = numero(m[1]) })
  tira(SERIES_X_REPS, m => { series = numero(m[1]); reps = numero(m[2]) })
  if (series == null) tira(SERIES_DE, m => { series = numero(m[1]); reps = numero(m[2]) })
  if (series == null) tira(SO_SERIES, m => { series = numero(m[1]) })
  if (reps == null) tira(SO_REPS, m => { reps = numero(m[1]) })
  if (reps == null && series == null) tira(TEMPO, () => {})

  let nome = resto
    .replace(/[([{][^)\]}]*[)\]}]/g, ' ')
    .replace(/[|,;:·•\-–—]+/g, ' ')
    .replace(/\s+/g, ' ')
    .trim()
  // "Agachamento com 80 kg" perde o "com" que sobrou na ponta, mas "Supino com halteres" fica
  // inteiro: só as palavras de ligação das bordas saem, nunca as do meio do nome.
  for (let antes = ''; antes !== nome; ) {
    antes = nome
    nome = nome.replace(LIGACAO_INICIO, '').replace(LIGACAO_FIM, '').trim()
  }
  // Sem letras não há nome, e um nome de uma letra só é sobra de formatação.
  if (nome.replace(/[^\p{L}]/gu, '').length < 3) return null
  // Uma linha sem nenhum número é exercício só se o nome parecer um (o catálogo decide depois).
  return {
    nome,
    series: series && series > 0 && series <= 20 ? series : null,
    reps: reps && reps > 0 && reps <= 200 ? reps : null,
    peso: peso && peso > 0 && peso <= 2000 ? peso : null,
  }
}

/**
 * O texto inteiro como rotinas.
 *   → { rotinas: [{ nome, exercicios: [{ nome, series, reps, peso, id, achado }] }], ignoradas: [] }
 * `id` é o exercício do catálogo que o nome casou; `achado` diz se casou.
 */
export function lerPlanoDeTexto(texto) {
  const rotinas = []
  const ignoradas = []
  let atual = null
  for (const bruta of String(texto || '').split(/\r?\n/)) {
    const linha = bruta.trim()
    if (!linha || separador(linha)) continue
    const titulo = tituloDeRotina(linha)
    if (titulo) { atual = { nome: titulo, exercicios: [] }; rotinas.push(atual); continue }
    const ex = lerExercicio(linha)
    if (!ex) { ignoradas.push(linha); continue }
    const achado = acharExercicio(ex.nome)
    // Uma frase solta ("segue o plano, qualquer coisa me chama") não é exercício: sem números,
    // sem casar com o catálogo e comprida demais para ser o nome de um movimento.
    if (!achado && !ex.series && !ex.reps && !ex.peso && ex.nome.split(/\s+/).length > 4) {
      ignoradas.push(linha)
      continue
    }
    ex.id = achado || null
    ex.achado = !!achado
    if (!atual) { atual = { nome: 'Treino importado', exercicios: [] }; rotinas.push(atual) }
    atual.exercicios.push(ex)
  }
  return { rotinas: rotinas.filter(r => r.exercicios.length), ignoradas }
}

const EMOJI = '🏋️'

/**
 * As rotinas lidas como um arquivo de plano do app (lib/plan-share.js parsePlan lê de volta).
 * O que o catálogo não conhece vira exercício próprio, com o nome que estava escrito.
 */
export function planoDeRotinas(rotinas, { unit = 'kg', nome = '' } = {}) {
  const proprios = []
  const vistos = new Set()
  const saida = rotinas.map((r, i) => ({
    id: importId('ri', r.nome + '|' + i),
    name: r.nome,
    emoji: EMOJI,
    ex: r.exercicios.map(e => {
      let id = e.id
      if (!id) {
        id = importId('cx', limpo(e.nome))
        if (!vistos.has(id)) {
          vistos.add(id)
          proprios.push({ id, n: e.nome, bp: bpFromName(e.nome) || 'waist' })
        }
      }
      return {
        id,
        sets: e.series || 3,
        reps: e.reps || 10,
        ...(e.peso ? { weight: e.peso } : {}),
      }
    }),
  }))
  return {
    opengym_plan: 1,
    name: nome,
    unit,
    week: {},
    routines: saida,
    customEx: proprios,
  }
}

const CHAVES_NOME = ['name', 'nome', 'exercise', 'exercicio', 'exercício', 'title', 'titulo', 'título', 'label']
const CHAVES_SERIES = ['sets', 'series', 'séries', 'numsets']
const CHAVES_REPS = ['reps', 'rep', 'repeticoes', 'repetições', 'numreps']
const CHAVES_PESO = ['weight', 'peso', 'carga', 'load', 'kg']
const CHAVES_FILHOS = ['exercises', 'exercicios', 'exercícios', 'ex', 'items', 'itens', 'routines',
  'rotinas', 'workouts', 'treinos', 'days', 'dias', 'sessions', 'sessoes', 'sessões', 'plan', 'plano']

const pega = (no, chaves) => {
  for (const k of Object.keys(no)) {
    if (chaves.includes(k.toLowerCase()) && (typeof no[k] === 'string' || typeof no[k] === 'number')) return no[k]
  }
  return null
}

/**
 * Um JSON qualquer (de outro app, de um site, escrito por alguém) como linhas de texto, para a
 * leitura normal entender. Um objeto que tem nome e uma lista dentro vira título de rotina; um
 * objeto que tem nome e números vira exercício.
 */
export function linhasDeJson(dado) {
  const linhas = []
  const visto = new Set()
  const anda = no => {
    if (Array.isArray(no)) { no.forEach(anda); return }
    if (!no || typeof no !== 'object' || visto.has(no)) return
    visto.add(no)
    const nome = pega(no, CHAVES_NOME)
    const filhos = Object.keys(no).filter(k => CHAVES_FILHOS.includes(k.toLowerCase()) && no[k] && typeof no[k] === 'object')
    if (nome && filhos.length) linhas.push('# ' + nome)
    else if (nome) {
      const s = pega(no, CHAVES_SERIES), r = pega(no, CHAVES_REPS), w = pega(no, CHAVES_PESO)
      const partes = [String(nome)]
      if (s && r) partes.push(s + 'x' + r)
      else if (s) partes.push(s + ' séries')
      else if (r) partes.push(r + ' reps')
      if (w) partes.push(w + 'kg')
      linhas.push(partes.join(' '))
    }
    for (const k of Object.keys(no)) if (no[k] && typeof no[k] === 'object') anda(no[k])
  }
  anda(dado)
  return linhas.join('\n')
}

/* ---------------------------------------------------------------- o catálogo -- */
// Achar o exercício do catálogo que um nome escrito em português quer dizer. O casador que vem do
// openGym (lib/import-csv.js matchExercise) foi feito para os nomes em inglês do conjunto de
// dados: ele joga fora letras com acento ("tríceps" vira "tr ceps") e desempata por regras de
// equipamento que não valem aqui. Este olha para os nomes do próprio catálogo do Repique.

const PAREM = new Set(['com', 'de', 'da', 'do', 'na', 'no', 'em', 'para', 'a', 'o', 'e', 'os', 'as',
  'um', 'uma', 'ao', 'aos', 'the', 'with', 'of'])
// Quando o texto não diz o aparelho, é este o mais provável: a barra antes dos halteres, e a
// máquina e o Smith só quando escritos. Serve para desempatar, não para decidir sozinho.
const APARELHOS = ['barra', 'livre', 'halteres', 'haltere', 'polia', 'maquina', 'smith', 'elastico',
  'kettlebell', 'banco', 'corda']

// Palavras que a academia troca à vontade. À esquerda o que as pessoas escrevem, à direita o que
// o catálogo usa.
const MESMA_COISA = { frente: 'frontal', frontal: 'frontal', pulley: 'polia', puxador: 'polia',
  voador: 'peck', peso: '', livre: '', serie: '', series: '' }

const fichas = nome => limpo(nome).replace(/[^a-z0-9\s]+/g, ' ').split(/\s+/)
  .map(p => (p in MESMA_COISA ? MESMA_COISA[p] : p))
  .filter(p => p && !PAREM.has(p))

let INDICE = null
const indice = () => (INDICE ||= EXDB.map(e => {
  const p = fichas(e.n)
  return { id: e.id, p: new Set(p), n: p.length, chave: p.slice().sort().join(' ') }
}))

/** Qual aparelho as palavras que sobraram sugerem: quanto menor, mais esperado. */
function ordemDoAparelho(sobras) {
  let ordem = APARELHOS.length
  for (const palavra of sobras) {
    const at = APARELHOS.indexOf(palavra)
    if (at >= 0 && at < ordem) ordem = at
  }
  return ordem
}

/**
 * O id do exercício que este nome quer dizer, ou null quando ficou em dúvida — e em dúvida é
 * melhor virar exercício seu, com o nome que você escreveu, do que gravar anos de treino no
 * exercício errado.
 */
export function acharExercicio(nome) {
  const q = fichas(nome)
  if (!q.length) return null
  const chave = q.slice().sort().join(' ')
  const todos = indice()
  const igual = todos.find(c => c.chave === chave)
  if (igual) return igual.id
  const pedido = new Set(q)
  // Primeiro exigindo todas as palavras; depois, se nada vier, deixando uma passar.
  return escolher(todos, pedido, pedido.size) || (pedido.size >= 2 ? escolher(todos, pedido, pedido.size - 1, 2) : null)
}

function escolher(todos, pedido, minimo, sobraMax = 3) {
  let melhor = null, posto = null
  for (const c of todos) {
    let juntas = 0
    const sobras = []
    for (const palavra of c.p) {
      if (pedido.has(palavra)) juntas++
      else sobras.push(palavra)
    }
    // Toda palavra escrita precisa aparecer: "supino inclinado" não é "supino declinado".
    if (juntas < minimo) continue
    // Longe demais do que foi escrito: vira exercício seu, com o nome que você deu.
    if (sobras.length > sobraMax) continue
    const atual = [sobras.length, ordemDoAparelho(sobras), c.n, c.id]
    if (!posto || menor(atual, posto)) { posto = atual; melhor = c.id }
  }
  return melhor
}

/** Compara dois postos campo a campo: o primeiro campo diferente decide. */
function menor(a, b) {
  for (let i = 0; i < a.length; i++) {
    if (a[i] === b[i]) continue
    return a[i] < b[i]
  }
  return false
}
