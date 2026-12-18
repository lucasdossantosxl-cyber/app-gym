import { expect, test } from 'vitest'
import { bootWait } from './boot.js'

// A abertura do Repique não tem construção para esperar: a tela do sistema já mostra a marca
// montada e a tela web continua dela. O openGym segurava a saída até o fim de uma repetição do
// halter, o que aqui só atrasava quem abre o app — chegava a 1,25 s parado com tudo pronto.
test('a tela de abertura sai assim que o app está pronto', () => {
  expect(bootWait(0, false)).toBe(0)
  expect(bootWait(100, false)).toBe(0)
  expect(bootWait(1050, false)).toBe(0)
  expect(bootWait(750 + 1250 * 3 + 1200, false)).toBe(0)
})

test('sem animação e sem medida também sai na hora', () => {
  expect(bootWait(300, true)).toBe(0)
  expect(bootWait(NaN, false)).toBe(0)
})
