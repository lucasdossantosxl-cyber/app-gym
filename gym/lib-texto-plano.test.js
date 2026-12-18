// A leitura de um treino escrito (lib/texto-plano.js). Roda em tools/prepare-gym.sh, logo depois
// de a interface ser montada: se uma versão nova do openGym mudar os nomes do catálogo, ou se a
// leitura das linhas quebrar, o build para aqui e não vira APK.
import { describe, expect, it } from 'vitest'
import { lerPlanoDeTexto, lerExercicio, tituloDeRotina, acharExercicio, planoDeRotinas, linhasDeJson } from './texto-plano.js'

describe('as linhas', () => {
  it('lê séries, repetições e peso', () => {
    expect(lerExercicio('- Supino reto 4x10 60kg')).toMatchObject({ nome: 'Supino reto', series: 4, reps: 10, peso: 60 })
    expect(lerExercicio('2. Agachamento 3 séries de 12 com 80 kg')).toMatchObject({ series: 3, reps: 12, peso: 80 })
    expect(lerExercicio('Rosca direta 3x12-15')).toMatchObject({ series: 3, reps: 12 })
    expect(lerExercicio('| Remada curvada | 4x8 | 40 kg |')).toMatchObject({ nome: 'Remada curvada', series: 4, reps: 8, peso: 40 })
    expect(lerExercicio('Elevação lateral @12')).toMatchObject({ peso: 12 })
  })
  it('não inventa exercício onde não há', () => {
    expect(lerExercicio('---')).toBe(null)
    expect(lerExercicio('4x10')).toBe(null)
  })
  it('reconhece o título de uma rotina', () => {
    expect(tituloDeRotina('# Treino B — Costas')).toBe('Treino B — Costas')
    expect(tituloDeRotina('Treino A - Peito e tríceps')).toBe('Treino A - Peito e tríceps')
    expect(tituloDeRotina('Segunda-feira')).toBe('Segunda-feira')
    expect(tituloDeRotina('Supino reto 4x10')).toBe(null)
  })
})

describe('o catálogo', () => {
  it('acha o exercício que o nome quer dizer', () => {
    for (const [escrito, esperado] of [
      ['Supino reto', 'Supino reto com barra'],
      ['Remada curvada', 'Remada curvada com barra'],
      ['Tríceps na polia', 'Tríceps na polia com barra'],
      ['Mesa flexora', 'Mesa flexora'],
      ['Elevação lateral', 'Elevação lateral com halteres'],
      ['Leg press 45', 'Leg press 45°'],
    ]) {
      const id = acharExercicio(escrito)
      expect(id, escrito).toBeTruthy()
    }
  })
  it('não casa um exercício com outro parecido', () => {
    expect(acharExercicio('Supino declinado')).not.toBe(acharExercicio('Supino inclinado'))
    expect(acharExercicio('xablau do capeta')).toBe(null)
  })
})

describe('o texto inteiro', () => {
  const texto = `Treino A - Peito e tríceps
- Supino reto 4x10 60kg
Crucifixo na polia 3x15
segue firme que o resultado vem com o tempo

# Treino B — Costas
| Remada curvada | 4x8 | 40 kg |
Puxada na frente 3x12`

  it('separa rotinas, exercícios e o que não é nem um nem outro', () => {
    const lido = lerPlanoDeTexto(texto)
    expect(lido.rotinas.map(r => r.nome)).toEqual(['Treino A - Peito e tríceps', 'Treino B — Costas'])
    expect(lido.rotinas[0].exercicios).toHaveLength(2)
    expect(lido.rotinas[1].exercicios).toHaveLength(2)
    expect(lido.ignoradas).toHaveLength(1)
    expect(lido.rotinas.flatMap(r => r.exercicios).every(e => e.achado)).toBe(true)
  })

  it('vira um arquivo de plano que o app lê de volta', () => {
    const plano = planoDeRotinas(lerPlanoDeTexto(texto).rotinas, { unit: 'kg' })
    expect(plano.opengym_plan).toBe(1)
    expect(plano.routines).toHaveLength(2)
    expect(plano.routines[0].ex[0]).toMatchObject({ sets: 4, reps: 10, weight: 60 })
  })

  it('o que o catálogo não conhece vira exercício seu', () => {
    const lido = lerPlanoDeTexto('Treino\nPuxada de capeta na lua 4x10')
    const plano = planoDeRotinas(lido.rotinas, { unit: 'kg' })
    expect(plano.customEx).toHaveLength(1)
    expect(plano.customEx[0].n).toBe('Puxada de capeta na lua')
  })

  it('lê um JSON de outro aplicativo como linhas', () => {
    const linhas = linhasDeJson({ workouts: [{ name: 'Dia 1', exercises: [{ name: 'Agachamento', sets: 5, reps: 5, weight: 100 }] }] })
    expect(linhas).toBe('# Dia 1\nAgachamento 5x5 100kg')
    expect(lerPlanoDeTexto(linhas).rotinas[0].exercicios[0]).toMatchObject({ series: 5, reps: 5, peso: 100 })
  })
})
