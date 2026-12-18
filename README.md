# Repique

Repique é o diário de treino para Android que antes se chamava **Meu Treino** e **Cadensolo**. O nome vem das batidas rápidas de um tambor e faz referência às repetições de cada série.

Registre musculação e cardio no Android, mesmo em modo avião. A interface de treino usa o openGym 1.4.6 com a lista de exercícios do próprio Repique: 549 exercícios em português, 265 deles com foto. Você pode treinar sem conta e guardar rotinas, sessões e medidas no aparelho.

**[Baixar o APK para Android 8.0 ou superior](https://github.com/lucasdossantosxl-cyber/app-gym/releases/latest/download/repique.apk)** · [Ver versões no GitHub](https://github.com/lucasdossantosxl-cyber/app-gym/releases)

O botão baixa o APK assinado da publicação mais recente. [Instruções de instalação e atualização](#baixar-e-instalar) · [SHA-256 do APK](https://github.com/lucasdossantosxl-cyber/app-gym/releases/latest/download/repique.apk.sha256)

## Novidades da versão 3.5.2

- **A abertura do app.** A marca agora cresce e o ponto dá um toque na tela de abertura do sistema,
  em vez de ficar parada esperando. A tela do sistema e a do app passaram a ser a mesma imagem, no
  mesmo preto do aplicativo — antes eram três quase-pretos diferentes no primeiro segundo e a marca
  renascia na passagem de uma para a outra.
- **Sem espera inventada.** A tela de abertura segurava o app até o fim de uma repetição do halter
  do openGym, uma animação que o Repique não tem: com tudo pronto, ficava até 1,25 s parado. Agora
  ela sai assim que o app pode desenhar.

## Novidades da versão 3.5.1

- **O aviso de versão nova volta a chegar.** O Android só deixa o app notificar depois de a pessoa
  permitir, e quem pedia essa permissão era a interface antiga — quem veio direto para a interface
  nova nunca era perguntado, e o aviso de atualização desistia calado. Agora a interface nova pede a
  permissão nos dois momentos em que atualizar está na cabeça de quem usa: quando o aviso de versão
  nova aparece na tela inicial e quando se toca em "Procurar atualizações".
- **A procura por versão nova acontece ao abrir o app.** Antes era só uma vez por dia, começando seis
  horas depois — com a economia de bateria do Android no meio, quem abria o app por pouco tempo podia
  nunca ser avisado. A verificação diária continua; agora há também uma assim que o app abre.

## Novidades da versão 3.5.0

- **Importar um treino escrito.** Em **Plano → ⋯ → Importar treino** dá para colar a ficha como ela veio — do WhatsApp, do bloco de notas, de uma planilha — ou escolher um arquivo `.txt`, `.md`, `.csv`, um PDF, um JSON de outro aplicativo ou ler um QR code. O app entende linhas como `Supino reto 4x10 60kg`, liga cada nome ao exercício do catálogo e mostra o que entendeu antes de salvar. O que ele não conhece entra como exercício seu, com o nome que estava escrito. Tudo é lido no próprio aparelho: nada é enviado para lugar nenhum.
- **Montar o peso por anilhas.** Na série, a linha de anilhas virou botão: toque nela, escolha as anilhas de um lado e o app soma a barra e põe o peso na série.
- **Check-in pelo Wellhub e pelo TotalPass.** A tela de check-in abre o aplicativo do benefício direto (ou a loja, se ele não estiver instalado). A carteirinha da academia continua logo abaixo, para quem usa cartão.
- **Tema de verão no lugar do de Natal.** De dezembro a fevereiro: sol, coqueiro, ondas e uma melancia escondida. O calendário do Advento e a neve saíram, e o pacote do tema ficou oito vezes menor.
- **Músculos certos no catálogo.** Mesa flexora, cadeira flexora, stiff e terra romeno apareciam como quadríceps; o levantamento terra, como dorsal. O mapa do corpo e as estatísticas agora mostram o músculo que o exercício realmente trabalha.
- **A primeira tela explica o app.** Em vez de um parágrafo, três linhas sobre o que ele faz, com um lembrete de que dá para importar o treino de outro aplicativo.
- **Duas rotinas não nascem com o mesmo nome.** A segunda "Nova rotina" vira "Nova rotina 2", então as listas de começar o treino param de parecer repetidas.
- **Palavras mais claras.** A aba do plano virou **Dias** (era "Horário"), e as configurações abrem em **Meu usuário**.
- **Saiu o pedido de apoio ao openGym.** O crédito ao projeto, que a licença AGPL exige, continua na tela **Sobre** e neste repositório.

| Importar um treino escrito | Montar por anilhas |
|---|---|
| ![Tela de importar com o treino colado e a prévia do que foi entendido](docs/importar-texto.jpg) | ![Anilhas escolhidas de um lado somando 100 kg](docs/anilhas.jpg) |

| Check-in pelo benefício | Tema de verão |
|---|---|
| ![Tela de check-in com Wellhub e TotalPass](docs/checkin-beneficio.jpg) | ![Tela de início com o sol e o coqueiro do tema de verão](docs/verao-inicio.jpg) |

## Novidades da versão 3.4.0

- **O aviso de versão nova está na interface de treino.** Em **Configurações → Sobre e atualizações** o app mostra a versão instalada, procura uma publicação mais recente e baixa o APK por dentro do app: o arquivo é conferido pela checksum antes de o instalador do Android abrir. Antes isso só existia no Repique clássico, que deixou de ter porta de entrada.
- **Um aviso na tela inicial.** Quando há versão nova, o app diz isso na tela de início, com o botão **Atualizar** que leva direto à tela de baixar.
- **A busca diária continua valendo.** O app pergunta ao GitHub uma vez por dia, em segundo plano, e avisa por notificação quando sai uma versão. Para desligar, segure a notificação e desative o canal **Atualizações do app** nas configurações do Android.
- **A versão mostrada é a do Repique.** A tela Sobre dizia a versão do openGym (1.4.6). Agora diz a do Repique e credita o openGym à parte.
- **Saiu a opção de abrir o Repique clássico.** A interface antiga não é mais aberta pelo app. Os registros dela continuam no aparelho e podem ser trazidos em **Configurações → Repique → Importar registros do clássico**. A conta, a cópia na nuvem e o perfil público viviam só nessa interface e, por enquanto, ficam fora de alcance.

| Aviso na tela inicial | Sobre e atualizações |
|---|---|
| ![Tela de início com o aviso de que há uma versão nova](docs/nova-aviso-versao.jpg) | ![Versão instalada e o botão de baixar a versão nova](docs/nova-atualizacao.jpg) |

## Novidades da versão 3.3.0

- **A lista de exercícios é a do Repique.** Os 280 exercícios do catálogo do Repique, com os nomes em português, as fotos e as instruções que já estavam no app. Do openGym ficaram os 269 exercícios que o próprio app usa nas escadas de skills, nos planos prontos, nas substituições e na importação de outros aplicativos. Antes eram 5.632 entradas traduzidas por máquina, ordenadas pelo nome em inglês e quase todas sem imagem.
- **Nomes em português de verdade.** "Supino reto com barra" no lugar de "Supino Reto Com Barra (Barbell Bench Press)". A lista está em ordem alfabética pelo nome em português.
- **A importação encontra os exercícios.** Trazer os registros do Repique clássico liga cada exercício ao do catálogo, com foto e músculos. Antes quase todos viravam exercícios avulsos sem imagem.

## Novidades da versão 3.2.0 no Repique clássico

Esses recursos são do Repique clássico. Desde a versão 3.4.0 essa interface não é mais aberta pelo app.

- **Filtrar por equipamento.** Na biblioteca ou ao adicionar um exercício à rotina, toque em **Equipamento**. Combine **Halteres** com o grupo **Peito** e digite “supino” para encontrar uma opção. **Qualquer equipamento** limpa esse filtro.
- **Planejar uma alternativa.** Ao editar a rotina, toque em um exercício e em **Escolher exercício alternativo**. Se o aparelho estiver ocupado no dia do treino, toque em **Trocar por…** antes de registrar a primeira série. A troca vale para aquela sessão. Ela mantém a meta, as séries e o descanso planejados e mostra o histórico do exercício escolhido.

## Novidades da versão 3.1.0

- **Uma marca só.** A abertura, o ícone e todas as telas mostram o logo e o nome do Repique. O logo, o nome, os ícones alternativos e as notas de versão do openGym saíram do app.
- **Abertura nova.** A primeira tela tem um botão só, **Começar**, e o app já abre em português.
- **Créditos corretos.** **Configurações → Sobre** informa que a interface de treino vem do openGym e aponta para o código dos dois projetos. Os links de apoio vão para o autor do openGym e **Relatar um problema** abre este repositório.
- **Menos itens que não servem aqui.** O grupo **Conexões** (relógios, assistentes e servidor próprio do openGym) saiu das configurações.

## Como o app está organizado

O Repique tem duas partes no mesmo APK:

- **Interface de treino**, que abre pelo ícone. Ela é baseada no openGym 1.4.6 e traz a lista de exercícios do Repique, o plano semanal e as estatísticas. Os dados dela ficam no aparelho, em um arquivo próprio.
- **Repique clássico**, o app das versões 2.x e 3.0, com a conta, a cópia na nuvem, o perfil público e a importação de fichas. Desde a versão 3.4.0 ele não tem mais porta de entrada: continua instalado, guardando os registros antigos para a importação, e ainda recebe fichas compartilhadas de outros apps.

Na primeira abertura depois de atualizar, a interface de treino copia as rotinas, os treinos e as medidas do clássico. Nada é apagado do clássico. Para copiar de novo, use **Configurações → Repique → Importar registros do clássico**.

A cópia vai em um sentido só. Treinos registrados na interface nova não aparecem no clássico e não entram na cópia na nuvem da conta. Para guardá-los fora do aparelho, use **Configurações → Dados e backup**.

| Abertura | Início | Exercícios | Estatísticas |
|---|---|---|---|
| ![Tela de abertura com o logo do Repique](docs/nova-abertura.jpg) | ![Início com a semana e o treino do dia](docs/nova-inicio.jpg) | ![Catálogo de exercícios](docs/nova-exercicios.jpg) | ![Estatísticas com sequência semanal](docs/nova-estatisticas.jpg) |

## Novidades da versão 3.0.0 no Repique clássico

- **Visual novo.** Logo novo, fundo neutro quase preto, destaque em verde-limão, títulos mais firmes e números de largura fixa. Os temas preto e claro e as outras cores de destaque continuam em **Perfil > Tema**.
- **Tipos de série.** Toque no número da série para marcar aquecimento, drop set ou série até a falha, anotar o esforço (RPE de 6 a 10) ou remover só aquela série. O aquecimento não entra no volume, nos recordes nem na progressão de carga, e volta pronto no treino seguinte.
- **Comparação série a série.** Ao concluir uma série, uma seta mostra se ela ficou acima, igual ou abaixo da mesma série do treino anterior.
- **Mais recordes.** Além da maior carga, o app avisa quando você bate o 1RM estimado ou faz mais repetições com uma carga que já usou. A tela de conclusão lista os recordes do treino ao lado de duração, volume e séries.
- **Anilhas na barra.** No menu **⋮** do exercício, veja quais anilhas colocar de cada lado para chegar à carga.
- **Mapa de atividade.** O Perfil mostra as semanas seguidas com treino e um mapa dos últimos seis meses, mais forte nos dias de maior volume.
- **Trazer o histórico de outro app.** **Importar** agora também lê o arquivo `.csv` exportado por Strong, Hevy, FitNotes e apps parecidos.

Atualizar da 2.x mantém rotinas, histórico e conta. O formato dos dados é o mesmo, com campos novos opcionais.

## Telas do Repique clássico

| Treinar | Treino em andamento | Importar ficha | Evolução | Resumo |
|---|---|---|---|---|
| ![Tela inicial com as rotinas](docs/tela-inicio.jpg) | ![Treino com cronômetro de descanso](docs/tela-treino.jpg) | ![Prévia da importação de um arquivo](docs/tela-importar.jpg) | ![Gráfico de evolução de um exercício](docs/tela-evolucao.jpg) | ![Calendário e totais](docs/tela-resumo.jpg) |

| Concluir e avaliar | Cronômetro | Meu mês |
|---|---|---|
| ![Folha de conclusão com avaliação em estrelas](docs/tela-concluir.jpg) | ![Cronômetro com voltas](docs/tela-cronometro.jpg) | ![Retrospectiva do mês](docs/tela-mes.jpg) |

| Abertura | Perfil e estatísticas | Medidas e peso | Calendário |
|---|---|---|---|
| ![Tela de boas-vindas com o logo novo](docs/tela-abertura.jpg) | ![Perfil com painel de estatísticas](docs/tela-perfil.jpg) | ![Evolução do peso](docs/tela-medidas.jpg) | ![Calendário com lembrete marcado](docs/tela-calendario.jpg) |

| Criar conta | Perfil de outra pessoa |
|---|---|
| ![Criação de conta com o aviso de privacidade](docs/tela-conta.jpg) | ![Perfil público com o botão de seguir](docs/tela-pessoa.jpg) |

## Baixar e instalar

1. No celular, [baixe a última versão publicada](https://github.com/lucasdossantosxl-cyber/app-gym/releases/latest/download/repique.apk) e abra o arquivo **repique.apk**.
2. Se o Android pedir, abra **Configurações**, ative **Permitir desta fonte**, volte e toque em **Instalar**.
3. Abra **Repique** pelo ícone na lista de apps.

### Atualizar

Se você já usa o Repique 2.x ou 3.x, abra o APK e toque em **Atualizar**. Instale por cima da versão anterior para conservar os registros no aparelho. Desde a versão 3.4.0, o próprio app baixa e instala a versão nova em **Configurações → Sobre e atualizações**.

Nas versões anteriores, a notificação pode baixar o arquivo com o nome `meu-treino.apk`. Ele contém o mesmo app assinado da publicação.

| Versão instalada | O app avisa que há versão nova? | Como atualizar |
|---|---|---|
| 2.2 ou mais nova | Com os avisos ligados, aparece uma faixa na aba Treinar. O Android também pode mostrar uma notificação se você concedeu a permissão. | Toque em **Baixar** e instale por cima. Nada é apagado. |
| 2.0 ou 2.1 | Não. Essas versões ainda não tinham o aviso. | Baixe pelo link acima, uma única vez, e instale por cima. Nada é apagado. |
| 1.x | Não. | Desinstale o app antigo e instale o novo. Os registros da 1.x não são transferidos. |

Para ver a versão instalada, abra **⋮ > Backup e atualização** na aba Treinar. Da 2.2 em diante ela também aparece no fim da aba Perfil.

Depois que o novo APK é publicado, o aviso pode aparecer com o nome antigo do app. A partir da 2.2, o app consulta a página de publicações deste repositório no GitHub uma vez por dia e sempre que é aberto. A consulta não envia nenhum dado seu. Na versão 3.4.0 em diante, a busca manual fica em **Configurações → Sobre e atualizações**, e o aviso diário se desliga pelo canal **Atualizações do app** nas notificações do Android.

Da versão 2.0 em diante o app é assinado com uma chave de release própria, e por isso cada versão nova instala por cima da anterior. A 1.x era assinada com outra chave, e o Android não deixa instalar por cima.

### Avisos do Android na instalação

Todo APK instalado fora da Play Store passa pelo Google Play Protect. O que cada aviso significa e o que este projeto faz a respeito, conforme a [orientação do Google para desenvolvedores](https://developers.google.com/android/play-protect/warning-dev-guidance) consultada em novembro de 2026:

- **"Feito para uma versão mais antiga do Android"** aparece quando o `targetSdk` do app está mais de dois níveis abaixo do Android do aparelho. A versão 1.1 mirava a API 34. A 2.0 mira a API 36.
- **"O Play Protect não conhece este app" / "Verificação recomendada"** aparece para qualquer app que o Google ainda não viu. Nenhuma mudança no código remove esse aviso. Toque em **Verificar app** e instale em seguida.
- **Registro de desenvolvedor.** O Google passou a exigir que apps sejam registrados por um desenvolvedor verificado. No Brasil a regra já vale para lojas de apps e, segundo o Google, chega às instalações diretas em 2027. Para o aviso de desenvolvedor não verificado não aparecer, registre o pacote `br.com.meutreino` e a impressão digital da chave (arquivo `signing-cert.sha256`) no [Android Developer Console](https://android.google.com/developerconsole). Há uma conta gratuita de distribuição limitada para uso pessoal.

O APK de distribuição usa assinatura v2 e v3. Antes da publicação, o GitHub Actions confere o certificado com a impressão digital registrada em [signing-cert.sha256](signing-cert.sha256).

A interface de treino declara as permissões dos recursos do openGym: câmera (ler código de barras e QR), microfone (comandos de voz), localização, inclusive em segundo plano (lembrete ao chegar à academia), NFC (check-in), biometria e Conexão Saúde. O Android só pede cada uma quando você usa o recurso, e o app funciona com todas negadas. Notificação, vibração e alarme exato continuam servindo ao aviso de fim de descanso.

## Primeira abertura do Repique clássico

Na primeira vez, você pode pedir uma sugestão de rotina, importar sua ficha ou explorar o app. Para voltar a essa tela, toque em **Perfil > Primeiros passos**.

## Rotinas

- **Sugerir rotina para mim**, na aba Treinar e no Perfil, faz quatro perguntas (objetivo, dias por semana, onde você treina e experiência) e monta uma divisão conhecida, como corpo inteiro, superior e inferior ou empurrar, puxar e pernas, com exercícios da biblioteca. Você confere e ajusta antes de salvar. São regras fixas, sem inteligência artificial, e não substituem a orientação de um profissional.
- Na aba **Treinar**, toque em **Nova rotina**, dê um nome e use **Adicionar exercícios**. A biblioteca tem 280 exercícios com instruções, busca e filtro por grupo muscular, dos quais 253 com fotos próprias. Entre eles estão versões unilaterais, na polia, na máquina e no Smith, e 28 atividades de cardio. Se o exercício não estiver lá, digite o nome e toque em **Criar como força** ou **Criar como cardio**.
- Toque em um exercício da rotina para ajustar séries, meta de repetições, carga inicial, incremento, unidade (kg ou lb), descanso, observação e link de vídeo.
- **Variação.** Qualquer exercício de força aceita uma variação, como "unilateral", "pegada neutra" ou um texto seu. O nome vira "Tríceps na polia com corda · unilateral", as fotos e o passo a passo continuam os do exercício original, e a variação ganha histórico e progressão de carga separados. Durante o treino, a opção fica no menu **⋮** do exercício.
- No menu **⋮** da rotina você pode editar, duplicar ou excluir. Excluir uma rotina mantém os treinos já registrados.

## Importar uma ficha de treino

Toque em **Importar** e escolha um arquivo **.md**, **.txt** ou **.pdf**, ou cole o texto. Também funciona pelo **Compartilhar** ou **Abrir com** de outro app. O Repique lê o conteúdo no próprio aparelho, mostra as rotinas encontradas para você conferir e só então salva.

O que ele entende:

```markdown
# Treino A - Peito e tríceps
- Supino reto 4x8-12 40kg descanso 90s
- Crucifixo inclinado 3x12
- Tríceps corda 3x15 descanso 60s

# Treino B - Costas e bíceps
| Exercício | Séries | Reps | Carga |
|---|---|---|---|
| Puxada frontal | 4 | 10 | 45kg |
| Rosca direta | 3 | 10 | 20kg |
- Esteira 15 min
```

- **Títulos** como `# Treino A`, `Dia 2 - Costas`, `Segunda: pernas` ou `Peito e tríceps:` começam uma rotina. Subtítulos como "Aquecimento" ficam dentro do treino.
- **Exercícios** em lista, lista numerada ou tabela: `4x10`, `3 x 8-12`, `3 séries de 12 repetições`, `3x30s`, `3x falha`. Em PDFs com colunas, `Supino reto 4 8-12 60s` também é lido.
- **Carga** (`40kg`, `20 lb`) e **descanso** (`descanso 90s`, `intervalo de 1min30`) são opcionais.
- Com uma faixa como `8-12`, a meta de repetições é o número maior.
- Nomes são comparados com a biblioteca: "Supino reto", "supino reto com barra" e "SUPINO" viram o mesmo exercício, com foto. "Tríceps corda unilateral" vira o tríceps na corda com a variação "unilateral". O que não for reconhecido entra como exercício seu, sem foto.
- PDFs precisam ter texto selecionável. Fichas escaneadas como imagem não são lidas. O limite é de 8 MB e 40 páginas.

## Trazer o histórico de outro app

Em **Importar > Histórico de outro app (.csv)**, escolha o arquivo exportado pelo app que você usava. O Repique reconhece as colunas pelo cabeçalho e foi testado com os formatos do Strong, do Hevy e do FitNotes; outros arquivos com data, exercício, carga e repetições por linha também funcionam.

- Antes de gravar, o app mostra quantos treinos e séries encontrou e o intervalo de datas.
- Dias que já têm treino no Repique ficam de fora, então importar o mesmo arquivo duas vezes não duplica nada.
- Aquecimento, drop set, série até a falha e RPE são mantidos quando o arquivo traz essa informação. Cargas em libras entram em lb.
- Exercícios com nome igual a um da biblioteca ganham foto e instruções. Os outros entram com o nome do arquivo, e você pode editar depois no histórico.

## Durante o treino

- Toque em **Iniciar** na rotina ou em **Iniciar treino vazio**. Cada série mostra apagados os valores sugeridos: a carga e as repetições do último treino, ou a carga maior quando você bateu a meta.
- Toque em **✓** para concluir a série. Se os campos estiverem vazios, o app usa os valores sugeridos. Para registrar outro valor, digite antes de concluir.
- O topo acompanha as séries confirmadas e o volume levantado (carga × repetições). Libras são convertidas para kg. Séries em placas e cardio entram só na contagem.
- Ao superar uma marca em uma série confirmada, aparece **Novo recorde** no exercício: maior carga, maior 1RM estimado ou mais repetições com uma carga já usada. Cada variação e unidade tem seus próprios recordes, e o primeiro treino de um exercício não conta como recorde.
- Toque no **número da série** para escolher o tipo (normal, aquecimento, drop set ou até a falha), anotar o esforço percebido (RPE) ou remover a série. O aquecimento aparece com a letra **A**, fica fora do volume, dos recordes e da progressão, e já vem pronto na próxima vez que você fizer o exercício. O drop set (**D**) conta no volume, mas não na progressão.
- Depois de concluir, a série mostra uma seta: para cima se a carga subiu (ou, com a mesma carga, as repetições), um sinal de igual se repetiu e para baixo se caiu, sempre em relação à mesma série do treino anterior.
- **Anilhas na barra**, no menu **⋮** do exercício, calcula as anilhas de cada lado para a carga, com barras de 20, 15, 10 e 7 kg ou sem barra, usando anilhas de 25 a 1,25 kg.
- A seta no canto superior recolhe o treino. Uma faixa no rodapé leva de volta a ele enquanto você consulta o histórico ou a biblioteca.
- O treino em andamento é salvo a cada alteração e continua lá se o app for fechado.
- Em cardio, cada atividade tem minutos, distância, velocidade (ou nível do aparelho) e calorias. Só os minutos são obrigatórios.
- Toque em **Concluir** para ver duração, volume, séries e os recordes do treino, dar de uma a cinco estrelas ao treino e escrever uma anotação. A avaliação e a anotação aparecem no histórico.
- Dá para concluir com séries em branco ou sem nenhuma série: o que estiver vazio ou incompleto fica de fora, e o treino é salvo com a data, a duração e a avaliação.
- **Encerrar sem salvar**, na mesma tela e no fim da lista de exercícios, descarta o treino sem registrar nada.

### Descanso entre séries

Concluir uma série de força inicia o descanso. A barra no rodapé mostra o tempo restante e permite tirar ou somar 15 segundos, pausar e encerrar. Toque no tempo para escolher outra duração ou definir o padrão do app. Cada exercício pode ter o próprio descanso, no botão com o relógio abaixo das séries.

Com o app fora da tela, uma notificação mostra a contagem regressiva e outra avisa quando o descanso termina. No Android 13 ou mais novo, o app pede permissão de notificação no primeiro treino.

### Como a próxima carga é calculada

Configure a **meta de repetições** e o **incremento** do exercício. Quando você completa todas as séries planejadas com a mesma carga e todas na meta ou acima, o treino seguinte abre com um aviso e a carga somada ao incremento já sugerida.

Por exemplo, com 3 séries planejadas, meta de 12 repetições e incremento de 2,5 kg, fazer **12, 12 e 12 repetições com 50 kg** gera a sugestão de **52,5 kg**. Com uma série abaixo da meta ou com cargas diferentes, o app sugere repetir a carga anterior. O último registro vem de qualquer treino com o mesmo exercício e a mesma unidade, não só da mesma rotina.

## Cronômetro

A aba **Cronômetro** funciona como o do relógio do celular: iniciar e pausar no botão central, **zerar** à esquerda e **marcar volta** à direita. A lista mostra o tempo de cada volta e o total, com a volta mais rápida em verde e a mais lenta em vermelho. Ele continua contando com a tela apagada, em outra aba ou com o app fechado.

## Histórico

- **Treinos** lista os registros por mês, com duração, séries, carga total, estrelas e anotação. Toque em um treino para ver todas as séries, editar ou excluir.
- **Exercícios** mostra cada exercício já treinado. Toque para ver maior carga, 1RM estimado (fórmula de Epley), volume e o gráfico de evolução. Toque em um ponto do gráfico para ver aquele treino.
- **Resumo** traz treinos na semana e no mês, semanas seguidas com treino, calendário e totais, incluindo minutos, distância e calorias de cardio.
- Em **Resumo > Séries por grupo muscular**, as setas do calendário escolhem o mês. Cada série de força conta uma vez no grupo principal do exercício. Exercícios sem grupo cadastrado aparecem em **Sem grupo**.
- **Meu mês** é a retrospectiva do mês ou do ano: quantas vezes você treinou e em quantos dias, tempo treinando, carga levantada, cardio, exercícios mais feitos, recordes de carga, dia da semana preferido, avaliação média e a comparação com o período anterior. As setas voltam para meses passados e o botão no fim compartilha o resumo como texto.

## Como fazer cada exercício

Toque na foto de um exercício, ou abra a aba **Exercícios**, para ver as duas fotos do movimento e a descrição da execução. O botão **Ver vídeos de execução no YouTube** abre uma busca pelo nome do exercício no YouTube ou no navegador. Para fixar um vídeo específico, cole o link no plano do exercício.

### Criar e editar exercícios

Na aba **Exercícios**, o botão **Novo** cria um exercício seu, com nome, tipo, grupo muscular, equipamento, descrição, foto e vídeo. O vídeo pode ser um link (YouTube, Instagram) ou um arquivo do celular. Os exercícios criados aparecem no filtro **Meus** e entram nas rotinas como os da biblioteca.

Em um exercício da biblioteca, **Trocar o vídeo ou anotar** escolhe o vídeo que o botão de vídeo abre e guarda anotações suas, como a regulagem do banco.

## Perfil e estatísticas

A aba **Perfil** guarda nome, foto, uma frase sobre você, sexo, data de nascimento e altura. Tudo é opcional.

No topo, o app mostra há quantas **semanas seguidas** você treina (uma semana conta com pelo menos um treino, e a semana corrente só quebra a sequência depois de terminar vazia) e o **mapa de atividade** dos últimos seis meses, com um quadrado por dia.

O painel de **Estatísticas** tem filtro de período (30 dias, 3 meses, 6 meses, 1 ano ou tudo) e mostra treinos, duração, volume, repetições e séries, exercícios diferentes e novos, e cardio. O gráfico de barras mostra treinos, duração, volume ou repetições por semana ou por mês. Toque em uma barra para ver o valor.

No mesmo lugar ficam o **Tema** (escuro, preto ou claro, com cinco cores de destaque), **Baixar meus dados** e **Privacidade**.

### Medidas e peso

Em **Perfil > Medidas e peso**, registre peso, gordura corporal e medidas como cintura, peito, braço e coxa. O app mostra o último valor, a diferença desde o primeiro registro, o IMC (com a altura do perfil) e o gráfico por registro, mês a mês ou ano a ano.

### Calendário e lembretes

Em **Perfil > Calendário e lembretes**, os dias treinados aparecem preenchidos e os compromissos, com um ponto. Toque em **Marcar** para agendar um treino, uma avaliação física ou qualquer lembrete, com repetição diária, semanal ou quinzenal. Com **Avisar no celular** ligado, a notificação aparece na hora marcada, mesmo com o app fechado ou depois de reiniciar o aparelho.

### Baixar meus dados

**Perfil > Baixar meus dados** salva os treinos e as medidas em planilhas `.csv`, que abrem no Excel e no Google Planilhas, ou o backup completo em `.json`. A planilha de treinos traz o tipo de cada série e o esforço anotado.

### Privacidade

**Perfil > Privacidade** explica o que o app guarda e onde, permite desligar a cópia automática e tem o botão **Apagar todos os dados deste aparelho**. Sem conta, nada do que você registra é enviado a alguém: a única conexão é a consulta de versão nova ao GitHub. Com conta, vale o [Aviso de Privacidade](PRIVACY.md).

Para mandar uma ideia ou relatar um problema, **Perfil > Enviar ideia ou problema** abre a página do projeto no GitHub.

## Conta, nuvem e pessoas

Criar conta é opcional. Em **Perfil > Entrar ou criar conta**, informe nome, e-mail e senha e aceite o [Aviso de Privacidade](PRIVACY.md). O login e o banco são do Firebase, do Google.

- **Backup na nuvem.** Com a conta, uma cópia das rotinas, treinos, medidas, calendário, exercícios criados e perfil é enviada a cada alteração. Ao entrar em outro aparelho ou depois de reinstalar, os dados voltam e são juntados ao que já existe, sem duplicar. Fotos de exercícios criados por você não vão para a nuvem.
- **Confirmação de e-mail.** O app envia um link para o seu e-mail. O backup funciona antes da confirmação; o perfil público, seguir pessoas e enviar ideias pelo app só depois.
- **Perfil público.** Depois da confirmação, o perfil fica público por padrão para quem tem conta no app: nome, foto, frase, total de treinos, tempo e carga somados, treinos nos últimos 30 dias, semanas seguidas e data do último treino. Peso, medidas, cargas por exercício e anotações nunca aparecem. Em **Conta**, o interruptor **Perfil público** tira o perfil do ar na hora.
- **Pessoas.** Em **Perfil > Pessoas**, busque perfis pelo nome, veja os números de cada um e toque em **Seguir**. As abas **Seguindo** e **Seguidores** mostram as suas listas.
- **Sair e excluir.** **Sair da conta** mantém os dados no aparelho e na nuvem. **Excluir conta** pede a senha e apaga o backup, o perfil público, as listas e a conta. Os dados do aparelho continuam nele.

Com dois aparelhos na mesma conta, o que foi registrado em cada um é somado. Um treino apagado em um aparelho pode voltar se ainda existir no outro.

## Backup: como não perder os dados

Além da conta opcional, três mecanismos protegem as rotinas e o histórico de quem não quer conta:

1. **Atualizar por cima.** Instalar uma versão nova sobre a anterior mantém tudo.
2. **Cópia automática em Downloads.** A cada alteração, o app grava `meu-treino-backup.json` em **Downloads/MeuTreino** (Android 10 ou mais novo). O arquivo fica fora da área do app e continua lá depois de desinstalar. Para desligar, use **⋮ > Backup e atualização**.
3. **Backup do Android.** Com o backup ligado em **Configurações > Google > Backup**, o Android guarda os dados do app na conta Google do aparelho e os devolve quando o app é reinstalado ou quando você configura um celular novo.

O backup inclui rotinas, treinos, medidas, calendário, exercícios criados e o perfil. As fotos não entram no arquivo `.json`, mas entram no backup do Android.

Para restaurar manualmente, toque em **⋮ > Backup e atualização > Restaurar backup** (ou no botão que aparece na tela inicial quando o app está vazio) e escolha o arquivo. A restauração junta o arquivo ao que já existe no aparelho, sem duplicar. **Salvar cópia em…** grava um backup onde você escolher, por exemplo no Google Drive.

## Para quem mantém o projeto

### Compilar e testar

Use JDK 21, Node.js 24 com npm, Git, Python 3 e o Android SDK configurado em `ANDROID_HOME` ou em `local.properties`. Na raiz do repositório, prepare a interface antes de executar o Gradle. O script baixa a revisão fixa do openGym, aplica as adaptações do Repique e prepara o catálogo.

```sh
bash tools/prepare-gym.sh
./gradlew :app:testDebugUnitTest
```

```sh
./gradlew :app:assembleDebug
```

Os testes rodam na JVM, sem aparelho: empacotamento do backup para a nuvem, números do perfil público, progressão de carga, tipos de série, recordes, comparação entre séries, sequência de semanas, mapa de atividade, anilhas, importação de histórico em CSV, leitura de fichas, descanso, cronômetro, retrospectiva, estatísticas por período, medidas, lembretes, sugestão de rotinas, exportação, biblioteca de exercícios e variações, migração do banco desde a versão 1 e backup.

### Assinatura e publicação

A automação [Testar e publicar APK Android](https://github.com/lucasdossantosxl-cyber/app-gym/actions/workflows/android-apk.yml) roda os testes em todo push e pull request. Na branch `main`, compila o APK de release, confere a assinatura e publica em Releases.

Crie a chave uma única vez:

```sh
sh tools/criar-chave.sh --github
```

O script gera a chave em `~/.meutreino/`, fora do Git, grava `keystore.properties` para builds locais, registra a impressão digital em `signing-cert.sha256` e envia os secrets `ANDROID_KEYSTORE_BASE64`, `ANDROID_KEYSTORE_PASSWORD`, `ANDROID_KEY_ALIAS` e `ANDROID_KEY_PASSWORD` com o GitHub CLI. Sem `--github`, ele mostra os comandos para você gravar os secrets. Faça commit de `signing-cert.sha256`: a automação recusa publicar um APK assinado com outra chave.

Guarde uma cópia da chave e da senha em um gerenciador de senhas. Sem elas, as próximas versões não instalam por cima das anteriores. Enquanto os secrets não existirem, a automação roda os testes e não publica nada.

### Firebase (login e nuvem)

A configuração do projeto está em `app/google-services.json`. Esse arquivo identifica o projeto e não dá acesso aos dados: quem protege os dados são as regras em [`firestore.rules`](firestore.rules).

A chave de API desse arquivo vai dentro de todo APK publicado, então ela não funciona como senha e o GitHub a aponta como exposta. O que impede o uso por terceiros é a restrição da chave no Google Cloud. Em [Credenciais](https://console.cloud.google.com/apis/credentials), abra a chave Android do projeto e configure:

1. **Restrições de aplicativo → Apps Android**, com o pacote `br.com.meutreino` e a impressão digital SHA-1 do certificado de assinatura.
2. **Restrições de API → Restringir chave**, deixando só Identity Toolkit API, Token Service API, Cloud Firestore API e Firebase Installations API.

Para builds de depuração entrarem na conta, adicione também o SHA-1 da chave de depuração.

No [console do Firebase](https://console.firebase.google.com), o projeto precisa de:

1. **Authentication > Método de login > E-mail/senha** ativado.
2. **Firestore Database** criado em modo de produção.
3. As regras de `firestore.rules` coladas em **Firestore Database > Regras** e publicadas. Sem isso, o banco recusa tudo ou fica aberto, conforme o modo escolhido na criação.

Para testar sem tocar no projeto real, use o emulador local (Node.js, `npm install -g firebase-tools` e um JDK):

```sh
firebase emulators:start --only auth,firestore --project demo-meutreino
```

```sh
python3 tools/testar_regras.py
```

```sh
./gradlew :app:installDebug -PfirebaseEmulator=true
```

O primeiro comando sobe login e banco falsos neste computador. O segundo confere as regras com contas de teste: dono lê e grava só o que é dele, ninguém age em nome de outra pessoa, perfil privado fica fechado. O terceiro instala no emulador do Android um build de teste que fala só com o emulador local.

### Biblioteca de exercícios

`tools/gerar_catalogo.py` gera `app/src/main/assets/exercises.json` e as fotos em `assets/ex/`. Para acrescentar um exercício, inclua uma linha na lista do script. No campo da foto, use o id do exercício no free-exercise-db, `=id-de-outro-exercício` para aproveitar as fotos de um exercício parecido (o app avisa que a foto é de outro exercício) ou deixe vazio para um exercício só com texto. Depois rode:

```sh
python3 tools/gerar_catalogo.py /tmp/catalogo
```

## Créditos

- O filtro por equipamento e a escolha de uma alternativa no Repique clássico foram inspirados nos recursos de planejamento do [openGym](https://github.com/DuarteSantos8/openGym#features).
- Fotos dos exercícios: [free-exercise-db](https://github.com/yuhonas/free-exercise-db), em domínio público (Unlicense). Nomes e descrições em português são deste projeto.
- Leitura de PDF: [PdfBox-Android](https://github.com/TomRoush/PdfBox-Android), licença Apache 2.0.
- A interface de treino vem do openGym 1.4.6, de Duarte Santos e colaboradores, sob a licença AGPL-3.0. Dela também ficam 269 exercícios do catálogo do openGym, com os nomes, músculos e instruções em português que o projeto escreveu; os outros 280 são do catálogo do próprio Repique. O nome e o logo do openGym não são cobertos por essa licença e não são usados. As mídias do Gym visual também não fazem parte do app. As adaptações estão em `gym/` e em `tools/prepare_gym.py`. [Código da revisão usada](https://github.com/DuarteSantos8/openGym/tree/97f0c91925106f505838e22e7cdc9ce49a323deb) · [Licença](gym/LICENSE) · [Créditos e avisos](gym/NOTICE.md)
- Outras ideias de interface vieram de [Workeeper](https://github.com/stslex/Workeeper), [Ember](https://github.com/lukr-99/workout-tracker) e [Eina](https://github.com/Gnottero/Eina). Nenhum código desses projetos foi copiado.
