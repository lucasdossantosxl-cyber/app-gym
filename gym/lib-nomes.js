// Nomes que não se repetem (Repique). Duas rotinas chamadas "Nova rotina" ficam idênticas em toda
// lista do app — na tela de começar o treino, no plano, no calendário — e a pessoa fica sem saber
// qual é qual. A segunda passa a nascer como "Nova rotina 2".

/** O primeiro nome livre a partir de `base`, olhando os nomes que já existem em `rotinas`. */
export function nomeLivre(rotinas, base) {
  const limpo = s => String(s || '').trim().toLowerCase()
  const usados = new Set((rotinas || []).map(r => limpo(r?.name)))
  if (!usados.has(limpo(base))) return base
  for (let n = 2; n < 999; n++) {
    const tentativa = base + ' ' + n
    if (!usados.has(limpo(tentativa))) return tentativa
  }
  return base
}
