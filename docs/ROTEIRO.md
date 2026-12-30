# Runo: roteiro do mod (Forge 1.20.1)
Terraplanagem e construção em grande escala que cabem no survival. Estado: **2ª versão, aprovada**; em programação.
Página ilustrada: `roteiro/` (`montar.py` gera `index.html`). Ícones e texturas: `art/icones.py`.

## Ideia em uma frase
Um grimório muda a paisagem: a magia explica por que a terra se mexe, a energia do pacote (FE) paga a conta, o material sai do estoque (Applied).

## História
Os **Runo** não construíam em cima da terra, combinavam com ela. O chão tem memória, e a **telurita** (cristal dourado que cresce dentro
da ametista) deixa escutar. Cada Runo tinha um **livro** que só escrevia o que o dono já tinha entendido; era ele que falava com o chão.
**Ilara**, a melhor deles, ergueu uma montanha fiado. A terra cobrou: arrancou de baixo da cidade o que faltava (os salões vazios do fundo
do mundo, as masmorras sem ninguém) e a telurita calou. Só o livro de **Tomé**, o aprendiz, ficou inteiro: as primeiras páginas são o
diário dele, o resto está em branco para quem joga, que tem o que eles não tinham: geradores.

Nome: "Agrimensores" foi recusado (longo, difícil fora do português). "Runo": poema em finlandês e estoniano; não achei sentido ruim na busca.

## As quatro leis (cada uma é uma regra de código)
1. **A terra não nasce nem some, só muda de lugar.** Aterrar gasta bloco; cortar devolve bloco. Faltou material, a obra para.
2. **Toda forma pede força.** Cada bloco custa FE. O livro é uma bateria FE comum: carrega em qualquer carregador do pacote.
3. **O que tem dono não se move.** Terreno protegido (Open Parties and Claims), baú, máquina, gerador de monstro e rocha-mãe ficam.
4. **O que a terra dá, ela dá de novo.** Todo ingrediente tem farm. Receita nova só entra com o farm escrito na tabela abaixo.

## O grimório
- **Solto:** com o livro na mão, clique esquerdo no ar; ele passa a flutuar ao redor de quem joga e libera as duas mãos.
- **Na segunda mão:** abre na mão esquerda, pose de leitura. Mesmas funções.
- **Tecla própria** (configurável): abre e fecha; agachado, chama de volta para a mochila. Com o livro aberto, **B** abre a tela dele.
- **Aberto, a barra de baixo vira as páginas:** 1 a 9 e a roda do mouse escolhem a página gravada. Fechado, volta a barra normal, intacta.
- **Botão do meio:** pega o bloco da mira (também o que só está desenhado, e de longe) e o põe na mão, para colocar à mão com o livro aberto: da mochila, ou uma pilha
  da base. A ferramenta sai da mão até se escolher uma página (número ou roda); no ar, o mesmo botão a traz de volta. Antes ele abria a tela; por isso a tela foi para o B.
- **Luneta de Telurita:** quem mediu a montanha de Ilara de longe jurava que a tocava com o dedo; a luneta guarda essa mão. É um poder: ocupa um lugar entre as ferramentas e vale
  enquanto o livro estiver aberto com ela dentro. Com a ferramenta fora da mão (botão do meio) e um bloco nela, o botão direito coloca até onde se vê, a 64 blocos (`handReach`).
  **Só coloca:** de longe não abre, não aperta, não quebra e não encosta em ninguém; balde, placa e vitória-régia ficam de fora. O botão esquerdo tira de volta só o que a própria pessoa
  colocou assim desde que abriu o livro, um clique por bloco, e nunca o que guarda coisas. No alcance normal nada muda: quem manda é o jogo. O terreno responde pelo lugar aonde o bloco vai.
- **Leque de modos:** um toque na tecla de modo passa ao próximo; segurada, abre todos em leque, cada um com o seu desenho. A roda ou um número escolhe.
- **Páginas:** prumo, estaca, runas, placa e elo são itens; colocados no livro viram página. Ordem livre, dá para tirar. São duas barras de nove, e só existem 18
  páginas: cabe tudo, e nenhuma fica num lugar de onde não se possa usar. V, ou correr + roda, passa de uma barra para a outra; a que está guardada aparece pequena ao lado.
  Da primeira barra, correr + roda para cima sobe para as ferramentas (abaixo).
- **Cinco espaços livres:** cada um leva uma ferramenta (picareta, pá, machado, paxel, as dos mods), uma pilha de até 5 Ampulhetas de Telurita, ou um item de poder, um de
  cada tipo. A graça é escolher: ferramenta quebra, ampulheta constrói (+70% cada). Quem acha uma ferramenta que faz o trabalho de três ganha lugar para mais ampulhetas, e quem leva poder leva menos.
- **As ferramentas** orbitam o livro. Ele escolhe a mais rápida por bloco, contando a Eficiência, ou quem joga trava uma. Entre duas iguais, a que tem Fortuna ou Toque de Seda fica com
  os blocos dela. Gasta durabilidade e vale o nível de mineração. Se nenhuma dá conta, o bloco fica. Ferramenta a 1 de quebrar para a obra.
- **Quebrar à mão com a ferramenta do livro:** **H** (ou correr + roda para cima) sobe da barra de runas para as ferramentas em cima dela; a roda ou 1 a 9 escolhe uma, ou a "melhor ferramenta", que
  muda conforme o bloco da mira; o mesmo gesto desce, e uma página ou o botão do meio também. Com ela na mão, o botão esquerdo quebra como se estivesse mesmo ali: velocidade, nível, encantamentos, o que cai,
  desgaste, e as de mods que levam mais de um bloco. É mineração comum, então não gasta energia, e o cadeado (que é das obras) não vale. A 1 de quebrar, ela para e avisa. O desenho não sente os golpes.
  Ampulheta e poder não se escolhem. Só quebra: não bate em bicho com a força dela, nem ara ou descasca; o botão direito abre porta e baú e não gasta o bloco escondido na barra. Quem manda é o servidor:
  a ferramenta só vai para a mão dentro de uma chamada, e volta ao lugar antes de qualquer outra coisa, então não há como duplicar nem perder (`Wield`).
- **Quem quebra é a ferramenta, quem constrói são as ampulhetas**, e uma coisa não compensa a outra. No corte a ferramenta vale o que vale na mão: a velocidade dela no bloco, com a Eficiência,
  dividida por 6, que é o ferro, entre 0,8 e 8. Colocar, pintar, secar e mover só olham para as ampulhetas, que também encurtam o tempo da construção no ar. O que quebra num toque (capim, flor) vale 1, e
  desfazer nunca fica mais lento por causa da ferramenta. Os dois ritmos aparecem em cima dos espaços, um com a picareta e outro com a ampulheta, e a conta de cada um ao passar o mouse.
- **Poder** (`Gift`): item que não quebra nada e dá alguma coisa a quem está com o livro aberto. Ocupa um espaço, um de cada tipo por livro, e esse é o preço de levar: quem
  voa tem um espaço a menos para ferramenta ou ampulheta. O Monólito não aceita, e o cadeado não o tranca.
- **Voo:** a Pluma de Telurita. Livro aberto, pluma no livro e energia: voa-se como no criativo, e desenha-se do ar. Fechou o livro, tirou a pluma ou acabou a energia, a pessoa desce devagar até o
  chão, sem se machucar; um aviso vem 15 segundos antes de a energia acabar. É emprestado (`Wings`): quem já voa por outro meio (criativo, anel, armadura) não paga nem perde o voo ao fechar o livro.
  Quem a Pluma leva quebra blocos à mão tão depressa quanto com o pé no chão (o jogo faz isso 5 vezes mais devagar para quem não pisa em nada, e continua assim para quem voa por outro meio).
  Começa com um pulo: os joelhos dobram num degrau de luz com runas e empurram, mais ou menos um bloco para cima. No ar, fitas de luz e runas giram em volta, e o corpo se inclina para onde vai; no chão, as asas ficam
  dobradas nas costas. Em primeira pessoa nada disso fica na frente do olho, e quem desenha vê menos ainda.
- **Em cima da barra:** a runa, o tamanho, o modo e as ferramentas em uso com o desgaste. Vida, armadura, fome e XP sobem para dar lugar.
- **Dono:** só o dono lê. Perdeu: 1 livro + 1 lasca chama de volta com tudo escrito.
- **Capas:** cobre, diamante (4 diamantes + 4 lascas), netherite (1 netherite + 8 lascas).

## No criativo
Pega um livro qualquer, abre e desenha. As leis 1 e 2 são do survival; a 3 vale igual.
- **As runas são emprestadas:** as 18 páginas aparecem nas duas barras, sempre na mesma ordem, e nunca viram item. O que a pessoa pôs de verdade no livro fica guardado nos mesmos lugares e volta com o survival.
  Na folha Páginas elas viram uma lista, e um clique escolhe e fecha o livro. A Luneta também é emprestada; a Pluma não (no criativo já se voa), e por isso as asas só aparecem para quem a tem no livro.
- **Não há conta:** a obra não pede bloco, ferramenta nem energia, e não devolve nada. O painel mostra só quanto sai e quanto entra, e os limites são os da capa de netherite. Refazer também é de graça, e a dívida
  de Ilara não se paga assim.
- **Um ritmo só:** 8.000 blocos por segundo (`creativeBlocksPerSecond`), dentro do mesmo teto por tique. Uma obra comum acaba em um ou dois segundos.
- **Trocar de modo no meio:** vale na hora, para a barra, a tela, a conta e a obra que está andando. Dali em diante ela cobra, ou para de cobrar.
- **Cada bloco lembra se foi pago** (`Gratis`, no diário do desfazer). O que saiu ou entrou de graça volta de graça, e o que foi pago volta pela mochila, em qualquer modo. Por isso desfazer num modo o que se fez no
  outro não cria nem perde nada. No criativo, desfazer uma obra do survival só dispensa a ferramenta: se os blocos que ela rendeu já foram usados, eles fazem falta.
- **Monólito:** é de graça enquanto o dono estiver ali, no criativo. Para os outros, e com o dono fora, cobra como sempre.
- **Desligar:** `free = false`, em `[creative]` no `runo-server.toml`. O livro volta a ser o mesmo em todos os modos.

## Rascunho (desenhar antes de pagar)
1. Clicar, selecionar, arrastar: holograma no lugar, custo zero. Vermelho sai, azul entra. O que sai mostra o buraco que vai ficar: o chão se abre e deixa ver as paredes e o fundo, escurecendo
   a cada bloco, com um risco a cada cinco e um fio nas bordas, num vermelho leve que deixa reconhecer cada bloco; a terra que ainda está lá aparece por cima, como um vidro. Quem olha de lado vê
   o contorno através da terra. A água não esconde nada disso, de fora nem mergulhado. Perto da mira, a profundidade do corte naquele ponto, a partir de dois blocos.
2. Conta ao vivo: do próprio corte, da mochila, do Applied, falta. Mais FE. Todo bloco aparece com o nome, no painel da direita e na folha Rascunhos: miúdo, muito bloco é igual.
3. Falta com receita no Applied: um clique manda fabricar.
4. Fechar o livro esconde o holograma; o rascunho continua salvo. Abrir de novo por perto mostra.
5. Executar com o livro (perto da obra) ou entregar ao Monólito (libera a vaga).

**Modelar:** o botão direito desenha e o esquerdo, em cima do desenho, subtrai com o mesmo pincel; fora do desenho ele minera como sempre. Desfazer e
refazer andam pela mesma fila (Z ou Ctrl+Z volta, Ctrl+Shift+Z avança); um traço novo apaga o que havia para refazer. Broto e Poço têm o modo **face
inteira**: anda junto tudo que está no mesmo plano do bloco pego, até o lado que a capa aceita, e a face de uma casa acaba onde começa o morro ao lado.

**Lapidar:** a Runa do Seixo trabalha em volume, não em altura: pole cantos, tira uma camada, põe uma ou lasca, em chão, parede e teto, no mundo e no que só está
desenhado. Lascar é o contrário de polir: mordidas e saliências que são do lugar, contadas a partir de como estava quando o botão foi apertado: segurar não afunda, apertar de novo vai além. No menor tamanho é bloco por bloco. O Vento só mexe na altura do chão, e tem força de 1 a 5 (a 2 é a de antes de haver escolha; começa na 3).
**Terraços:** a Runa da Planície nivela tudo na altura do primeiro bloco, ou leva cada coluna ao degrau mais próximo, de 2, 3, 4 ou 6 blocos, contado desse mesmo bloco. O morro
continua morro e a borda segue as curvas de nível. Passar de novo não muda o que já está no degrau.
**Oca por dentro:** o que a Montanha e o Broto erguem, e o que a Planície enche, pode ser só uma casca de dois blocos (`Husk`), fechada por todos os lados: em cima, na encosta, na quina, na borda do pincel e na da área da Estaca.
Liga-se no fim do leque do modo, desligada de saída, e cada runa lembra a sua. O miolo não é posto nem cobrado, e a conta diz quantos blocos ele poupa. **Oca é não encher, nunca é cavar:** o que já estava ali
(terra, planta, água, tronco) fica como estava, e a casca apoia nele. O que cai ganha por baixo uma camada do que não cai (areia, arenito; pó de concreto, concreto; o resto, pedra), que entra na conta. Enquanto é só
desenho, ou espera na fila, o vazio conta como cheio para quem desenha por cima, e o que se corta nele torna a fechar, com a mesma casca. Depois de pronta é uma caverna como outra qualquer: escura, onde monstro nasce se houver
lugar, e quem cava entra. O limite da capa conta os blocos postos, com até quatro vezes tantos lugares ao todo.

**Montanhas:** pico, serra, mesa, duna e cratera, todas na altura pedida e dentro do tamanho do pincel. A serra vai da esquerda à direita de quem ergue e a duna tem o lado íngreme à frente;
a direção é a do momento em que se começa, e uma linha no chão a mostra antes. A cratera cava uma bacia abaixo do terreno, e essa terra paga parte da borda.
**Pintar:** a Runa do Musgo espalha a mistura de cinco jeitos: ao acaso; por altura, do pé do morro apontado (ou da área marcada) até o topo; por inclinação, do plano
aos paredões; só no lugar do tipo de bloco tocado primeiro; ou em **gradiente**. A ordem é a ordem em que os blocos foram escolhidos. Onde dois se encontram, a borda é irregular.
**Gradiente:** do primeiro bloco escolhido ao último, de um lugar a outro: segurar onde vai o primeiro e arrastar até onde vai o último. Onde dois se encontram não há faixa, os grãos de um aparecem no outro (`Blend`), e a
roda, arrastando, diz quanto: de "só onde se encontram" até "o caminho todo". As pontas são puras, e quem tem mais partes ocupa um trecho maior. Pinta a terra, o paredão e o que está só desenhado, na largura do pincel; quando
sobe mais do que anda, como numa parede, pega tudo que está perto da linha, e começado dentro da área da Estaca pega a área inteira. As linhas também o têm, no fim do leque do modo: a trilha, a linha e a parede do Compasso vão do
primeiro ponto ao último, e a linha fechada vai e volta. No que fica no ar, areia e cascalho cedem o trecho ao vizinho que não cai. Molde e rio não têm gradiente.
**Onde a tinta pega** (`Mask`, `Soil`, `Coat`): o traço fica no que ele começou. Começado no terreno, contorna as casas; começado numa casa, deixa o terreno. Quem decide é o bloco em que o botão desceu, e não cada passada. O tipo do bloco não basta para
saber de quem ele é (as casas de vila têm parede de pedregulho, arenito e neve, e no deserto a rua é do mesmo bloco da parede), então conta como ele está: com tanta coisa atrás e embaixo quanto há num morro, é do terreno; fino, de pé, ou com o vão embaixo,
é parede ou telhado. Terra, areia, cascalho e caminho são sempre terreno. O chão de dentro da casa é da casa. É contado sobre o mundo e a fila, sem o desenho: pintar duas vezes é igual a uma. No leque do modo, depois dos cinco jeitos, a pessoa escolhe:
automático, só o chão que se pisa, só a encosta, ou tudo, e isso se combina com qualquer jeito. O que o pincel toca e não pinta tem um contorno fino na prévia. Escada, laje e o que mais tem forma são pintados com a mesma peça do material novo, virada
como estava; se o material não tem a peça, ficam como estão (no "tudo", viram bloco inteiro, como sempre foi).
**Este vira este** (`Pairs`): com a Runa do Musgo na mão, a folha da direita do `N` mostra os blocos que existem embaixo do pincel e em volta, ou na área da Estaca, com quantos são, e ao lado no que cada um vira: um bloco, ou a mistura. Quem não tem nada
ao lado nunca é pintado. O bloco apontado quando a folha abre vem em primeiro. Vale para o pincel e para a área marcada, de uma vez. Até 32 pares, guardados no livro; uma chave na folha, ou a última figura do leque, põe os pares de lado sem os perder.
Com eles em uso o automático não filtra nada, porque os pares já disseram tudo; "só o chão" e "só a encosta" continuam valendo.
**O botão esquerdo com quem usa mistura** (`Deed`: Musgo, Semente, Compasso, Trilha): com tinta ao alcance da borracha ele apaga, e nunca escolhe; longe dela, escolhe. Num beiral que cobre a tinta, ou logo embaixo dela (até 8 blocos), não faz nada. Embaixo da mira está escrito qual dos três, e de que bloco, antes do clique. Logo depois de apagar,
outro clique no mesmo lugar não faz nada. O `Z` logo depois de escolher devolve a mistura como era; depois de um traço, é o traço que ele desfaz.
**Espelho:** o Prumo também é espelho, um ou dois. O traço é feito de novo do outro lado, sobre o terreno de lá, e cada lado paga a própria conta. Mudar de lugar continua um só.
**Marcar:** arrastar a Estaca marca uma área; um clique numa construção ou numa árvore marca ela inteira (`Whole`): tudo que encosta no bloco e não é terreno. Folha que nasceu fica com o tronco dela, então a árvore do lado não vem junto. Outro clique marca só o bloco.
**Mistura:** até seis blocos, cada um com uma a nove partes (`Mix`): a roda em cima do bloco, no livro, muda a parte dele. Vale para tudo que usa mistura (Musgo, Compasso, Trilha, Semente); por altura e por inclinação, quem tem mais partes fica com a faixa mais larga.
**Formas:** a Runa do Compasso ergue linha, parede, piso, caixa, disco, torre, cúpula, esfera, cone e a superfície entre duas linhas. Aperta-se num ponto (o centro, nas redondas) e arrasta-se até o outro;
a roda, arrastando, muda a altura, e na linha a curva: arco para cima, corda para baixo. Agachar + roda deixa cheia ou oca, e cada forma lembra a sua espessura e a sua altura.
O material é o bloco em que se começou, ou a mistura escolhida com o botão esquerdo, a mesma do Musgo. Ela só ocupa ar, folha e mato: nunca cava e não troca tronco, que pode ser
a viga de uma casa. Parede, caixa e torre descem até o chão onde o terreno cai. A forma para de crescer no lado que a capa aceita, em vez de ser recusada.
**Trilhas:** a Runa da Trilha faz curva por vários pontos: cada clique finca um poste, clicar de novo no último termina, e segurar o botão desenha à mão livre. O esquerdo, ou o
desfazer, tira o último poste. O chão fica plano de lado a lado, sobe no máximo meio bloco por bloco andado (nunca íngreme demais para andar) e o barranco vem ao encontro dela. No chão ela não aterra lago: onde a água não dá pé (dois blocos de fundura ou mais) o trecho vira ponte sozinho, um bloco acima da água, com pilares e a mesma
regra da ponte; no raso ela passa pelo fundo, como caminho. Vale também para o molde (o que não tem pilar ganha um) e para o meio degrau.
Sem bloco escolhido é terra batida, com a borda comida pelo mato, e se paga com terra; ou a mistura do Musgo. A linha se suaviza sozinha: passa a até um bloco de cada poste, sem as quinas
deles, e o traço à mão perde a tremida (`Curve.walked`, `Curve.soft`), mas começa e acaba onde se mandou. A trilha de terra engorda e afina devagar; a de blocos tem borda limpa e largura certa.
Ela também vira **ponte** ou **túnel**, e aí só as pontas encostam no chão. O piso da ponte é inteiro de uma ponta à outra: deita na terra das margens
(o que é construído fica) e, se uma margem é até dois blocos mais alta, a ponte vai no nível dela e desce logo na outra ponta, sem degrau solto no meio (`Curve.floor`). A ponte reta fica
sobre pilares com uma viga por cima, a cada dez blocos no máximo, contados só onde há vão, e eles vão até o fundo; a roda a arqueia (e o arco engrossa onde apoia) ou a deixa
pender, sem passar de um degrau por bloco. O túnel é uma abóbada: fecha a água, a lava e o cascalho que encontrar, tapa o chão onde houver caverna e, com blocos escolhidos, é revestido inteiro.
Sem escolher, os dois usam pedregulho, ou o bloco em que o primeiro poste foi fincado, se não for do terreno.
**Superfície entre duas linhas** (`Loft`): telhado, casco, vela, tenda, encosta. Marca-se a primeira linha ponto a ponto, um clique no último a encerra e ela fica na mão; marca-se a segunda, e a prévia já estica blocos de uma até a
outra, acompanhando o ponteiro. Segurar e arrastar faz uma linha inteira de uma vez: dois traços, um telhado. A segunda com um ponto só termina em ponta; clicar no primeiro ponto fecha as duas em volta. A roda a faz estufar ou afundar,
agachar + roda é a grossura, para dentro. Com o mesmo número de pontos nas duas, cada um puxa o seu par; com cantos, dobra como um telhado de quatro águas; com curvas, vai em passo igual. A conta garante que não há buraco nem bloco
solto. Os pontos das duas linhas continuam vivos, como os de qualquer linha, e o gradiente vai da primeira à segunda.
**Linhas com pontos:** a trilha, o rio, e a linha e a parede do Compasso são linhas que passam por pontos (`Line`, `Lines`), e cada ponto continua vivo até a obra ser mandada, mesmo com a linha já desenhada. O que está
embaixo da mira decide o que o botão faz, e acende: num ponto, segurar e arrastar o leva para outro lugar, e a roda o ergue ou afunda (no rio, a roda é a profundidade; com a tecla de agachar, a largura); na própria linha,
quando ela está na mão, um clique põe mais um ponto ali; o esquerdo tira o ponto aceso, ou o último. Clicar no último termina, clicar no primeiro fecha em volta, e um clique num ponto de uma linha já desenhada a põe de novo
na mão. Longe de um ponto, nada muda: o clique finca, segurar desenha à mão. Clicar em cima de uma linha desenhada começa outra dali, que é como se faz um desvio. Um ponto erguido vale para a linha toda: a trilha no chão
leva a terra junto, em aterro ou em corte, ainda sem passar do que se anda; a ponte, a linha e a parede passam por aquela altura. No leque do modo, depois dos jeitos da runa, a linha passa para reta com cantos, tracejada
(começa e acaba com um traço) e fechada. A régua anda com ela: um nó a cada cinco blocos, um número a cada dez, e embaixo da mira o comprimento e a altura. O desfazer volta um passo por vez.
No servidor (`Strand`), cada rascunho guarda as últimas dezesseis linhas, com o que cada uma pôs e o que havia antes. Mudar um ponto é tirar a linha (`Lift`) e traçar de novo por outros pontos, num passo só: o que veio depois
dela é refeito por cima, e o que foi pintado ou apagado nela fica. Linha que está na mão de alguém que vira a página, sai ou guarda o livro volta como era. As linhas não se guardam em disco: depois de reabrir o mundo, ou
de mandar a obra, o que está desenhado é só desenho.
**Moldes:** como a trilha é feita também se desenha (`Mold`, `MoldScreen`; agachar + tecla de modo). O molde é um pedaço de caminho visto de trás, pintado bloco por bloco: até 11 de largura,
9 de altura (6 acima do piso, 2 abaixo) e 16 de comprimento, e a trilha o repete do primeiro poste ao último, no chão, por cima ou por dentro, seguindo as curvas (`Cast`). Numa curva cada
poste aparece uma vez só por repetição, o piso não fura e a cerca não se parte. O que está marcado como pilar desce até o chão embaixo da ponte. A roda alarga: o meio se repete e as bordas
continuam as mesmas. O livro guarda doze, cinco já dentro dele e mais três prontos na tela (jardim, estrada de sítio, muralha), e lê um do mundo pela área da Estaca. Só entra bloco que um item paga e que não guarda nada dentro; cada um é cobrado.
Onde o caminho sobe um degrau, a cerca ou o muro sobe junto e não se parte. A tela mostra todos em miniatura, com a trilha simples em primeiro; os prontos (`Mold.examples`) só ocupam lugar no
livro quando são usados ou pintados por cima. Pintar vale na hora, e o que está escolhido quando ela fecha é o que a trilha faz dali em diante: quem tem pilar vira ponte sozinho, a mina vira
túnel, e quem não tem volta ao chão, a não ser que a pessoa já tenha mexido no modo. Abre-se por agachar + tecla de modo, pela última figura do leque da tecla de modo, ou pelo livro.
Só para trocar, nem é preciso abri-la: com a Runa da Trilha na mão, a folha do `N` mostra no pé todos os moldes em miniatura (`Shelf`), e um clique escolhe o da próxima trilha, pela mesma regra.
**Meio degrau:** a Ladeira, a Trilha no chão e a ponte têm um modo em meio degrau (`Steps`): laje onde o chão fica meio bloco mais alto e escada onde a laje não basta, para subir andando, sem pular. O material é o que foi escolhido, contanto que exista laje dele (o nome diz: `oak_planks`, `oak_slab`, `oak_stairs`, em qualquer mod); sem escolha, é o bloco onde a rampa começa, ou pedregulho se for terra. Lajes e escadas são pagas como qualquer bloco.
**Cada peça no lugar dela** (`Paving`): laje e escada escolhidas para uma trilha, ponte ou túnel, em qualquer modo, não são sorteadas pelo chão. No plano vai bloco inteiro ou, se só há laje, laje deitada rente à terra; a laje faz o meio degrau; a
escada só entra onde o caminho sobe, virada para a subida e com as quinas certas. Escolheu escada e nenhuma laje: não há meio degrau, e cada bloco de subida é uma escada. Escolheu laje e escada: laje na subida leve, escada na forte (mais de um bloco
a cada quatro). O que faltar para isso vem do mesmo material, e a conta mostra antes. Grama e terra servem de piso, nunca de viga ou pilar. No molde, a laje e a escada pintadas no piso ficam como foram pintadas.
**Semear:** a Runa da Semente planta onde a terra está nua e a planta pega: mato e flores em manchas, juntas num lugar e ralas no outro, e mudas com distância entre elas. O mesmo lugar recebe
sempre a mesma planta, então passar duas vezes é igual a uma. Mato e flor comum se pagam com o próprio item ou com farinha de osso, que é como o jogo os faz nascer; mudas e plantas raras, só
com o item. As plantas têm lista própria, separada da mistura do Musgo. Os dois últimos modos são o contrário: ceifam o que cresce, ou também a árvore inteira, e o que cai vai para o estoque como em
qualquer corte. Lavoura e cana ficam, porque têm dono; tronco sem folha natural também, porque pode ser parede de cabana.
**Chover:** a Runa da Chuva cai sob o pincel e escorre a partir dali: cada lugar manda a água para o vizinho mais baixo, os fios se juntam, e quanto mais água mais fundo o sulco. Onde a encosta
acaba, a terra fica. Sai exatamente o que entra, bloco por bloco, então ela gasta energia e quase nenhum material. Pedra se gasta menos que terra, e o que não é natural não se gasta nem recebe
terra. Quatro modos: garoa, chuva, tempestade e deslizamento, que faz um paredão descer até virar encosta. Dentro de uma estaca, a cerca segura a água.
**Encher e secar:** a Runa da Maré é primeiro o lago, depois o nível. Mirar a água, ou a margem perto dela, acende o lago inteiro, com o tamanho e a altura; mirar não muda nada. Segurar e puxar leva a face toda
para cima ou para baixo, e soltar desenha. Um clique na margem, ou na encosta de um buraco seco, traz a água até aquele bloco; no fundo do buraco, até a borda. Um lago já desenhado se puxa de novo, a partir de onde está.
Ela para no ponto mais baixo da borda, nunca transborda, e uma luz marca onde escaparia. No outro modo, com barragem, o que falta da borda é erguido até a altura pedida, pelo caminho que gasta menos blocos; se
a barragem ficar grande demais para um desenho, a água para na borda e a tela diz por quê. Sem esse modo não entra bloco nenhum que não seja cerca.
Um lago que dá no mar, ou é maior que um desenho, nunca é pego inteiro: uma cerca fecha a parte de quem usa. Vai no estreito, se houver um de até 24 blocos; senão, em volta de um pedaço redondo, e só nesse
caso o tamanho conta. Quem quer outro lugar segura o botão de ataque e traça uma linha de margem a margem; ela serve também para mexer em metade de um lago fechado, e um clique na água a tira. A Estaca continua sendo limite. Para subir, a cerca só existe
acima da água de hoje; para descer, vai até o nível novo. Ela aparece na prévia antes de qualquer clique, numa cor própria.
O que fica é água parada, dentro e fora da cerca. Cerca de madeira, muro, laje e escada que ficam debaixo d'água se encharcam, a não ser que a água escapasse por eles; ao secar, ficam, e ficam secos. O balde é só emprestado
(um basta), e cada bloco de água custa a energia de um bloco posto.
**Escolher os blocos:** `N`, com o livro aberto no mundo, serve ao que está na mão. Havendo desenho, abre a lista de blocos dele, já na primeira linha que falta. Sem desenho, abre o que a runa da mão tem para escolher
(mistura, plantas, moldes). Só sem nada disso vai direto à obra que espera bloco. `N` ou Esc volta na hora. Ao lado da folha saem tiras de papel (`Slips`), uma para o desenho, uma para a runa e uma para cada obra da fila,
com o que falta em vermelho: um clique passa de uma à outra, também com a escolha de um bloco aberta, e trocar o bloco de uma não mexe nas outras. O painel do canto diz primeiro o que
falta, e a tecla. Clicar numa linha abre a folha de escolha; o desenho todo troca aquele bloco pelo escolhido e a conta muda junto. Vem primeiro, em verde, o que a pessoa tem em quantidade
bastante, somando mochila, baú ou rede e o próprio corte, e descontando o que as outras linhas vão gastar.
O que fica enterrado aceita qualquer enchimento, mas nunca gasta o que falta para as partes que exigem aquele bloco. A folha mostra quais servem e quais a pessoa tem.
**A família vai junto:** trocar um material leva a escada, a laje, a cerca, o muro, a porta, o botão, o tronco e as outras peças dele que estão no desenho, cada uma virada como estava, num passo só do desfazer.
Uma faixa na folha mostra essas peças e quantas são; com o ponteiro sobre um bloco oferecido, cada uma já aparece como vai ficar, antes do clique. O bloco clicado troca exatamente como foi pedido. Nas outras, o que
o material novo não tem vira o parente mais próximo (cerca vira muro, muro vira cerca, madeira vira tronco) ou fica como está, e a faixa diz. Um clique na faixa, e só o bloco clicado troca. Pedir outra forma
(terra no lugar da escada) é só daquele bloco. Quem é da família de quem sai das receitas, dos nomes e das etiquetas do jogo, então vale para os blocos de outros mods.
**Deixar de fora:** o primeiro da lista de troca não é um bloco: é nenhum. Um clique, e aquele bloco sai do desenho ou da obra: não é cortado, não é posto e não é cobrado, e **o lugar fica como está hoje no mundo**
(chão continua chão, ar continua ar; nunca abre buraco). Sai só o bloco clicado: a família fica, e a faixa diz isso com o ponteiro ali. O que se apoiava nele (lanterna pendurada, tapete, porta, muda, areia, cascalho) e
ficaria sem apoio sai junto, e a folha diz quantos antes do clique; o que ainda tem onde ficar, porque ali já há chão, fica. Cerca e muro se religam como se ele não existisse, e a folhagem de um tronco que saiu passa a ser
das que não murcham. Uma obra que parou por falta daquele bloco segue sozinha. O que ficou de fora aparece na outra folha, com nome e quantos, e um clique traz de volta; volta só o que tem onde se apoiar. `Z` desfaz num passo.
Uma linha pega de novo e movida continua sem ele. Vale onde a troca vale: no desenho e nas obras do livro, não nas que já foram entregues ao Monólito. O enchimento que ninguém vê não se deixa de fora: qualquer coisa serve ali.

**Fila de obras:** `X` sempre põe em execução. Parado, o livro começa; trabalhando, o desenho novo entra no fim da fila (até 8, `works` na configuração do servidor). O livro faz uma por vez, na
ordem. `X` sem nada desenhado não para nada: diz quantas há e qual tecla cancela. `N` mostra a fila: cada obra com o que VAI gastar de blocos, energia e tempo, já descontado o que as de antes
levam e somado o que elas cortam, e o total de todas. Ali se troca um bloco de uma que espera, a ordem, ou se tira uma; "Cancelar todas" fica só ali, sem tecla.
- **Nada é pago antes da vez.** A fila não reserva nem gasta: mostra previsão.
- **Desenha-se sobre o que vai ser:** o traço, a prévia e a conta partem do mundo com as obras da fila já feitas, nos dois lados. O holograma do que está na fila é mais apagado que o do desenho.
- **`Shift + X` cancela a que está andando**, e a próxima começa. O que falta volta a ser desenho, junto com o que estava desenhado em cima dela; `X` de novo continua, na frente da fila, como a
  mesma obra: um desfazer só leva tudo. Por isso um cancelamento sem querer não custa nada. Desenhar mais nele, apagar ou desfazer encerra essa espera.
- **Ordem:** a que foi desenhada em cima de outra nunca passa na frente dela.
- **`Z`** tira da fila a última que entrou, se ela não começou. A que começou, cancela-se antes. Obra pronta não se desfaz enquanto houver na fila outra desenhada no mesmo lugar.
- Longe demais, em outra dimensão ou fora do jogo, a obra espera onde está, e a fila fica salva no mundo.
- O fim grande, com luz e música, é o da última; entre uma e outra, só um toque.

**Obra a que falta alguma coisa:** depois de uns 2 segundos sem o bloco, ela fica esperando na fila, marcada, e a próxima passa na frente, menos a que foi desenhada em cima dela. Ela volta
sozinha quando há tudo o que falta, ou uma boa carga (256) do bloco por que parou, e não a cada bloco que se apanha no caminho; `X` sem nada desenhado manda tentar já. Trocado o bloco na lista,
segue sozinha. É a mesma obra: um desfazer só devolve tudo o que foi pago. A do Monólito espera no lugar, e a fila dele não troca de ordem. Ao desfazer, o que volta ao
lugar espera pelo que ainda vai ser quebrado; só fica de fora o bloco que não está em lugar nenhum.

**No máximo 2 rascunhos por pessoa.** Distância separa: a menos de 128 blocos (mesma dimensão) é o mesmo; mais longe abre o segundo; num terceiro
lugar o livro pergunta qual largar. Rascunho que volta de um Monólito e não acha vaga espera por uma, guardado.

**Obra gigante:** vai em pedaços. O que limita não é a distância do Monólito, é o tamanho de um rascunho (capa e Monólito): blocos demais num só pesam na tela, na
rede e no mundo salvo. Por isso o Monólito guarda até 8 rascunhos e faz um depois do outro, a até 256 blocos dele, ou 512 com o Coração. A tela dele mostra a fila, com o que cada um vai gastar.
Enquanto trabalha, ele mantém carregado todo o terreno da obra, mesmo sem ninguém por perto; parado por falta de algo, só o lugar onde parou.
Ele trabalha ao mesmo tempo que o livro, então não aceita um rascunho desenhado em cima do que o livro ainda vai fazer.

## Applied
- O Elo liga o livro clicando em **qualquer bloco da rede** (cabo, terminal, ponto de acesso), ou pondo o livro, ou a página, no espaço do ponto de acesso, como o
  terminal (`GridLinkables`). Alcance igual ao do terminal: algum ponto de acesso ligado dessa rede precisa alcançar quem usa. Ligou e não alcança: avisa na hora.
  A folha Páginas mostra o passo que falta: acende o Elo na mochila e, na barra, o lugar dele; depois diz como usar.
  As cartas do AE Infinity Booster valem; elas mudam só o terminal por mixin, então o Elo olha a carta por conta própria.
- **Monólito:** um bloco da rede encostado em qualquer dos três blocos dele basta, sem ponto de acesso. Sem cabo: Elo na mão e clique nele, e ele fica ligado aonde o livro
  está. Sem elo próprio, copia o do livro na entrega. A tela dele mostra a que está ligado. A rede só responde com o lugar dela carregado.
- Contar e tirar pelo armazenamento da rede; cortar devolve para a rede (cheia: mochila; cheia também: a obra para, nunca joga no chão).
- Fabricar o que falta pelo serviço de fabricação da rede. FE da rede pelo Applied Flux (`FluxKey`), opcional.
- Sem Applied, o Elo liga num baú. O mod funciona sem o Applied instalado.
- Ligar de longe é pôr a mão ali: o servidor pergunta ao dono do terreno como num clique de perto (`RightClickBlock`), e baú trancado continua trancado.

## Jornada
| Capítulo | Item | O que faz | Receita (a calibrar) |
|---|---|---|---|
| 1. O zumbido | Lasca de telurita | sai de aglomerado de ametista crescido, o que tem pingos de ouro (1 em 8, e cada nível de Fortuna soma metade disso); vale 20 mil FE | achado, depois ninho |
| | Grimório | tudo acima; diário nas primeiras páginas | acorda com a 1ª lasca |
| 2. Escutar antes de mexer | Prumo (página) | curvas de nível acesas no chão, altura de cada ponto; no modo espelho, o traço sai também do outro lado, ou nos quatro cantos, e cada lado paga a própria conta | 1 lasca, 2 cobres, linha |
| | Estaca (página) | clique e arraste; quatro estacas de luz e o fio | 1 lasca, 2 gravetos, lã vermelha |
| 3. A primeira conversa | Ninho de telurita (bloco) | cresce telurita; vira farm. Muito raro, um geodo novo já nasce com um (mais ou menos 1 em 20, `nestChance`) | 4 blocos de ametista, 4 lascas, gravado com o livro |
| | Runas: Planície, Vento, Ladeira, Broto, Poço, Musgo, Seixo, Compasso, Trilha, Semente, Chuva | nivelar, suavizar, rampa, erguer (extrude), afundar (intrude), pintar, lapidar, formas, estradas, semear, erosão | pedra lisa, 2 lascas, tema |
| 4. O chão lembra | Placa de Memória (página) | copiar, girar, espelhar, colar, uma vez, em fileiras ou semeando um bosque; ou mover a construção | 4 cobres, 4 lascas, livro |
| | Elo (página) | Applied ou baú | 2 lascas, corrente, pérola do Ender |
| 5. A obra grande | Monólito | executa rascunho entregue, camada por camada; miniatura flutuando em cima | aço, obsidiana, bloco de telurita |
| | Ampulheta de Telurita | +70% cada para colocar, pintar e mover; até 5 em cada espaço livre, no livro e no Monólito | 4 diamantes, 2 blocos de telurita, 2 vidros, relógio |
| | Luneta de Telurita (poder) | coloca o bloco da mão até onde se vê, a 64 blocos; ocupa um lugar entre as ferramentas | luneta, 4 pérolas do Ender, 2 blocos de telurita, 2 diamantes |
| 6. A montanha de Ilara | Coração da Montanha | melhora o Monólito | estrela do Nether, netherite, telurita |
| | Pluma de Telurita | dá voo a quem está com o livro aberto; ocupa um espaço do livro. A terra que escuta também sabe soltar quem a carrega | Coração da Montanha, 2 estrelas do Nether, 2 netherites, 2 blocos de telurita, 2 membranas de phantom |
| | Runas: Rio, Montanha, Maré | leito com margem natural; morro com erosão; encher ou secar um lago | pedra lisa, 4 lascas, tema |

Temas das runas: Planície pedra lisa a mais, Vento pena, Ladeira escada de pedra, Broto muda de árvore, Poço balde, Musgo musgo, Seixo cascalho, Compasso bússola, Trilha botas de couro, Semente sementes, Chuva espeleotema pontudo, Rio argila, Montanha ardósia, Maré alga.
Final: erguer a montanha pagando tudo. Conquista "Dívida quitada"; prêmio só de aparência.
Saíram da 1ª versão: Cinzel (virou a ferramenta de luz conjurada na mão), Diário (virou o livro), Mesa de Maquete (o rascunho faz o papel; a miniatura foi para o Monólito).

## Farms (conferidos nos jars e na config deste pacote)
| Ingrediente | Farm |
|---|---|
| Telurita | ninho + quebrador de bloco, e mais com Fortuna; o ninho está em `forge:budding` e `ae2:growth_acceleratable`, para o acelerador valer (qualquer um que apresse o tique aleatório serve); os cristais novos ficam em `ae2:blacklisted/annihilation_plane`, para o plano de aniquilação só colher o agregado |
| Terra / grama | Mekanism `sand_to_dirt` (areia + bio) / Create `filling/grass_block` (terra + água) |
| Pedra, cascalho, areia | gerador de pedregulho e triturador |
| Cobre, ferro, ouro, carvão, diamante, detritos ancestrais | broca a laser do Industrial Foregoing; minério de diamante também no gerador sobre rocha-mãe (`cobblegen.json5`) |
| Aço, obsidiana | Mekanism; lava com água |
| Vidro, relógio e bússola (ouro, ferro e redstone) | areia do triturador na fornalha; ouro, ferro e redstone na broca a laser, redstone também de bruxa |
| Estrela do Nether, pérola do Ender | Hostile Neural Networks (modelos Wither e Enderman) |
| Membrana de phantom | Hostile Neural Networks (modelo Phantom, 8 por previsão); sem ele, os phantoms de quem não dorme. O élitro ficou de fora da Pluma porque não tem farm |
| Luneta (cobre e lasca de ametista) | cobre na broca a laser; a ametista brota de novo no geodo, e um quebrador de bloco colhe o agregado crescido |
| Alga (kelp) | cresce sozinha dentro da água; observador e pistão cortam |
| Espeleotema pontudo | cresce sozinho no teto, sob bloco de espeleotema com água em cima |
| Lã, linha, livro, couro, pena, semente, muda, musgo, argila | animais, aranha, cana, árvore, farinha de osso; argila: lama escorrida com espeleotema |

## Preço por bloco
Régua: Building Gadgets 2 neste pacote cobra 50 (construir, colar), 100 (trocar) e 200 (destruir, recortar).

| Ação | FE | Material |
|---|---|---|
| medir, marcar, desenhar | 0 | nada |
| cortar | 100 | devolve o bloco, gasta 1 de durabilidade |
| aterrar ou colar cópia | 50 | gasta o bloco |
| colocar de longe, com a Luneta | 50 | gasta o bloco da mão |
| tirar de volta o que se colocou de longe | 0, e não devolve energia | devolve o bloco |
| pintar | 100 | gasta o novo, devolve o antigo |
| mover construção | 200 | nada |
| desfazer | não devolve energia | devolve e retoma os blocos |
| refazer uma obra | paga como da primeira vez | retoma os blocos |
| voar com a Pluma | 1.000 por segundo no ar (`flight`); parado no chão, nada | nada |

São dois ritmos, em blocos por segundo, e o tempo de uma obra é a soma dos dois: o que se corta, pelo primeiro, e o que se coloca, pelo segundo.

| Quem faz | Rascunho | Cortar, com ferro | Colocar, sem ampulheta | Bateria |
|---|---|---|---|---|
| Capa de cobre | 32 x 32 | 60 | 16 | 100 mil |
| Capa de diamante | 64 x 64 | 180 | 48 | 500 mil |
| Capa de netherite | 128 x 128 | 450 | 120 | 2 milhões |
| Monólito | 64 x 64 | 750 | 200 | cabo |
| Monólito com Coração | 128 x 128 | 2.250 | 600 | cabo |

| Cortar: a ferramenta | Vezes | No livro de netherite |
|---|---|---|
| mão, madeira, pedra, ou a errada para o bloco | 0,8 | 360/s |
| ferro | 1 | 450/s |
| diamante | 1,33 | 600/s |
| netherite | 1,5 | 675/s |
| ferro com Eficiência III | 2,67 | 1.200/s |
| netherite com Eficiência V | 5,83 | 2.625/s |
| o máximo | 8 | 3.600/s |

| Colocar, pintar e mover: as ampulhetas (até 5 por espaço, 5 espaços; +70% cada) | Ampulhetas | No livro de netherite |
|---|---|---|
| três ferramentas e dois poderes | 0 | 1x: 120/s |
| três ferramentas, ou uma que faz tudo e dois poderes | 10 | 8x: 960/s |
| uma que faz tudo e um poder | 15 | 11,5x: 1.380/s |
| uma ferramenta que faz tudo | 20 | 15x: 1.800/s |

Uma construção que muda de lugar fica 3,5 s no ar sem ampulheta, 1,75 s com 10 e 1,4 s com 20.
A base do corte é alta porque as ampulhetas deixaram de contar nele: ninguém pode quebrar mais devagar do que na 1.0.0, nem com ferro e 20 delas (há um teste para isso, `nobody_is_slower_than_before`).

**Teto:** todas as obras juntas gastam no máximo 15 dos 50 ms de cada tique (`workMilliseconds`); o que não couber espera o próximo. O livro cabe com folga: com netherite e Eficiência V são uns 8 ms por
tique. Só o Monólito com Coração e a melhor ferramenta bate no teto, por volta de 4.500 blocos/s cortados; sem ele, passava de 60 ms por tique. O número da tela é o que se promete, e no teto o servidor manda.

Exemplo: nivelar 32 x 32 com 3 blocos de diferença média, metade corte e metade aterro = 3.072 blocos e 230.400 FE.
Minério no caminho é quebrado com a ferramenta, como se fosse à mão (não tocar deixaria minério flutuando).

## Na tela
Vale a régua do Natureza Viva: bonito com e sem shader, sem esconder a visão, sem pesar.
- **Abrir:** o livro gira até a frente, abre num clarão, folhas viram até a runa, o símbolo sobe da folha e fica aceso.
- **Conjurar:** cada runa materializa uma ferramenta de luz na mão (régua, rastelo, cunha); trocar de número desfaz uma e forma outra.
- **Rascunho:** fio de luz entre estacas; a forma cresce enquanto arrasta.
- **Cortar:** rachaduras de luz na grade, ferramentas descem girando, blocos voam em arco até onde serão usados ou para dentro do livro.
- **Aterrar:** blocos saem do livro, crescem no caminho, assentam com poeira.
- **Som:** nada se repete logo: cada traço, corte e assento tem de 6 a 9 gravações; o botão segurado vira um pincel baixo com uma melodia que troca de instrumento.
- **Volume:** já vem suave, e se escolhe no livro, na folha do idioma: dez barras para os sons e dez para a música, com clique ou roda, ouvindo na hora. O que se repete muito recua sozinho (`Loud`) e volta a ser
  o que era depois de meio minuto sem tocar; o que diz como vai a obra recua menos.
- **Música da obra:** cinco, sorteadas, e nunca uma das duas últimas: a marcha, a roda, a procissão, a corrida e a manhã. O toque de ordem já é tocado por quem vai tocar a música, então a diferença se ouve no próprio X.
  Ela cresce com a terra; numa obra curta já começa cheia, numa comprida uma passa a vez para outra. Se a obra para por falta de bloco e volta dentro de um minuto, é a mesma obra, e a música é a mesma.
  Na fila a música cresce com o conjunto e não para entre uma obra e outra; a que já tocou uns 20 segundos passa a vez quando o livro vai para a próxima. Pôr na fila tem um som próprio e pequeno (pena e tambor): nada começa ali.
- **Suavizar:** onda como vento no mato; o chão assenta atrás dela.
- **Copiar / mover:** a cópia encolhe e dobra para dentro da página / a construção sobe com torrão de terra e pousa.
- **Monólito:** miniatura da obra se completando; anéis giram conforme a energia.
- **Voar:** um sopro de penas de luz nos pés de quem sobe, asas pequenas de luz nas costas, uma pena que se solta de vez em quando, e a descida em espiral quando acaba. Quem voa não vê nada na
  frente dos olhos. O ar só se ouve em movimento: parado para construir, silêncio.
- **Guia:** o índice inteiro cabe nas duas folhas em que ele abre, em quatro grupos (primeiros passos; o livro e a obra; runas; base e ajuda; 16 linhas em cada folha, e está cheio), com o ícone de cada coisa. Tudo que o mod faz tem linha
  ali: função nova ganha capítulo e aula curta, e o capítulo que toca noutro assunto tem uma linha que leva até ele.
- **O que cada tecla faz**, ao lado da vista (`Hints`): uma linha por ação, e nenhuma quebra, em idioma nenhum. À esquerda o gesto, desenhado (`Cue`): o mouse com o botão aceso, ou a tampa da tecla, com um relógio para
  segurar, uma seta para arrastar, puxar ou empurrar, e as duas pontas da roda. Onde o lugar importa (num ponto, na linha, no último, fora deles, no que está desenhado), um sinalzinho antes da palavra. O nome da tecla vem
  sempre das configurações de quem joga. Só aparece o que se pode fazer naquele momento: a linha com pontos na mão, a cópia já feita e o espelho já posto mudam a lista, e o que é novo entra deslizando. Embaixo, menor, o que
  vale para toda runa: modos, desfazer e fechar. O botão apertado afunda e acende na linha do que ele está fazendo. Some depois de 14 s, ou de vez com `hints`. Os mesmos desenhos ficam sob a mira, na conta e nas cenas do guia.
- **Faltou recurso:** luz vermelha apaga, o que estava no ar pousa. "A terra não vende fiado."

## Técnica
- Mod novo, de servidor **e** cliente (todos que entram precisam ter). Obra em fatias por tick, fila salva no mundo (sobrevive a reinício).
- **Conteúdo do livro mora no servidor, por jogador** (páginas, ferramentas, rascunhos, FE); o item só aponta. Livro chamado de volta invalida o antigo: sem duplicar.
- O livro flutuando é desenho no cliente de todos; o item continua na mochila, então não se perde ao morrer longe, trocar de dimensão ou sair.
- Barra trocada só na tela e na tecla; os itens da barra não saem do lugar. Conferir convivência com os mods que mexem na barra.
- Holograma: malha guardada por pedaço, refeita só quando o rascunho muda, desenhada só com o livro aberto e por perto.
- Rascunho guarda a diferença (bloco novo por posição). Na hora de executar, confere o mundo de novo: o que mudou nesse meio tempo entra na conta.
- Quebra e colocação disparam os eventos normais do Forge (proteção de terreno, registro, outros mods).
- Placa segurada e arrastada repete a cópia em fileiras (`Row`, a mesma conta no servidor e na prévia). Cada uma pousa no chão que tem embaixo; com agachar, todas na altura da primeira. O que foi pego para mudar de lugar continua sendo um só.
- Placa também semeia (`Grove`): os últimos modos espalham cópias, cada uma virada para um lado. O lugar de cada uma é do terreno, não da mão, então passar duas vezes não planta duas. Só nasce em chão natural, nunca por cima do que foi construído; o que cairia dentro da terra fica de fora, e se isso for mais da metade ela não nasce.
- Placa grava `.nbt` do jogo, o mesmo formato das plantas do Create. Conteúdo de baú nunca é copiado (senão duplica item).
- Estudo e reaproveitamento: WorldEdit (GPL-3: suavização por mapa de altura, formas, máscaras), FastAsyncWorldEdit (GPL: trabalho em
  fatias), VoxelSniper-Reimagined (LGPL-2.1: erosão), Litematica (LGPL-3: holograma e lista de material), Building Gadgets 2 (MIT: custo
  no survival), Create (MIT: plantas). Com código do WorldEdit dentro, o Runo fica GPL-3.

## Ordem de construção
1 motor (cortar, aterrar, estoque, energia, desfazer, proteção) → 2 livro (voo, mão, barra, páginas, encaixes) → 3 rascunho e conta → 4 prumo, estaca, runas, ninho →
5 elo com o Applied → 6 placa → 7 Monólito → 8 capítulo final → 9 diário e receitas. Sai tudo numa entrega; cada passo testado com e sem shader, e com um segundo jogador.

## Falta decidir
Ok na 2ª versão (nome Runo, grimório, dois rascunhos a 128 blocos). O que os números viram depois de jogar.
