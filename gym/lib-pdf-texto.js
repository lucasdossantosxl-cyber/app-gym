// Tirar o texto de um PDF (Repique), sem biblioteca nenhuma: o personal manda a ficha em PDF e
// ela vira linhas para lib/texto-plano.js ler. Lê os fluxos de conteúdo do arquivo, descomprime o
// que estiver comprimido (FlateDecode, com o DecompressionStream do próprio navegador) e junta o
// que os operadores de texto desenham.
//
// É uma leitura aproximada, de propósito: um PDF escaneado é imagem e não tem texto nenhum, e um
// PDF com fonte embutida de codificação esquisita pode sair embaralhado. Por isso o que foi lido
// aparece na tela, editável, antes de virar treino.

const latin = new TextDecoder('latin1')

async function inflar(bytes) {
  for (const formato of ['deflate', 'deflate-raw']) {
    try {
      const fluxo = new Blob([bytes]).stream().pipeThrough(new DecompressionStream(formato))
      return new Uint8Array(await new Response(fluxo).arrayBuffer())
    } catch { /* tenta o próximo, e depois desiste */ }
  }
  return null
}

const ESCAPES = { n: '\n', r: '\n', t: '\t', b: '', f: '', '(': '(', ')': ')', '\\': '\\' }

/** Uma string de PDF, com as barras invertidas resolvidas. */
function destrava(s) {
  return s.replace(/\\(\d{1,3}|[\s\S])/g, (_, c) => {
    if (/^\d+$/.test(c)) return String.fromCharCode(parseInt(c, 8))
    return c in ESCAPES ? ESCAPES[c] : c
  })
}

// As strings desenhadas e os operadores que mudam de linha. O resto do fluxo é posição e fonte.
const TOKENS = /\((?:\\[\s\S]|[^\\()])*\)|\bT[*dD]\b|\bTj\b|\bTJ\b|\bET\b|'|"/g

function textoDoFluxo(conteudo) {
  let saida = '', linha = ''
  let m
  TOKENS.lastIndex = 0
  while ((m = TOKENS.exec(conteudo))) {
    const token = m[0]
    if (token[0] === '(') { linha += destrava(token.slice(1, -1)); continue }
    if (token === 'Tj' || token === 'TJ') continue
    // Td, TD, T*, ET, ' e " trocam de linha no documento.
    if (linha.trim()) saida += linha.trim() + '\n'
    linha = ''
  }
  if (linha.trim()) saida += linha.trim() + '\n'
  return saida
}

/** O texto de um PDF inteiro, linha por linha. Vazio quando o arquivo é só imagem. */
export async function textoDePdf(buffer) {
  const bytes = new Uint8Array(buffer)
  const bruto = latin.decode(bytes)
  const partes = []
  const inicio = /stream\r?\n?/g
  let m
  while ((m = inicio.exec(bruto))) {
    const de = m.index + m[0].length
    const ate = bruto.indexOf('endstream', de)
    if (ate < 0) break
    inicio.lastIndex = ate
    const corpo = bytes.subarray(de, ate)
    const aberto = await inflar(corpo)
    const conteudo = latin.decode(aberto || corpo)
    if (/\bTj\b|\bTJ\b/.test(conteudo)) partes.push(textoDoFluxo(conteudo))
  }
  return partes.join('\n').replace(/\n{3,}/g, '\n\n').trim()
}

/** Verdadeiro quando os primeiros bytes são de um PDF. */
export const ehPdf = bytes => latin.decode(new Uint8Array(bytes).subarray(0, 5)) === '%PDF-'
