<img src="art/logo.png" width="160" align="right" alt="">

# Runo

**Um grimório que muda a paisagem sem roubar no survival.** Minecraft 1.20.1, Forge 47.2 ou mais novo.

*[Read it in English](README.md)*

Ferramenta de terraplanagem costuma ser coisa do criativo. O Runo traz isso para o survival e cobra o preço: todo bloco colocado sai do seu
estoque, todo bloco cortado volta para ele, quem cava é a sua picareta, e a energia (FE) move tudo.

Primeiro você desenha, de graça. Um holograma mostra o que sai (vermelho) e o que entra (azul), com a conta inteira do lado. Quando gostar, o
livro faz a obra na sua frente, bloco por bloco.

## O que ele faz

- **O grimório flutua do seu lado.** Solte com um clique esquerdo no ar, ou leia na outra mão. Com ele aberto, a barra vira as páginas do livro, e
  `1` a `9` e a roda do mouse escolhem uma. Seus itens ficam onde estavam.
- **Suas ferramentas moram no livro.** Picareta, pá e machado orbitam em volta. Ele escolhe a certa para cada bloco, e valem nível de mineração,
  Fortuna, Toque Suave e durabilidade.
- **Dois rascunhos ao mesmo tempo,** guardados até você querer. Desenhar a menos de 128 blocos de um rascunho continua ele.
- **Desfazer** um traço, ou uma obra inteira já pronta.
- **Ele ensina fazendo.** O guia dentro do livro vai passo a passo, do primeiro cristal ao primeiro morro. Cada passo é uma cena que se levanta da
  página e espera por você: quebrar os cristais, acordar o livro, desenhar no terreno, mandar fazer. O livro se escreve em runas, vira as páginas
  com magia e conhece as suas teclas e as receitas do seu mundo.
- **A ajuda está onde a dúvida aparece.** Um "?" ao lado de cada título do livro e do Monólito abre o guia no parágrafo certo, e um botão traz de volta.
- **Fala dez idiomas,** e você escolhe um no próprio livro, sem mudar o idioma do jogo.
- **Todo mundo vê a obra.** A página em uso vira uma ferramenta na sua mão, em primeira e em terceira pessoa, e quem está por perto vê você usar.
- **Tudo dá para farmar,** a começar pela telurita, o cristal por trás de tudo.

| Página | O que faz |
|---|---|
| Prumo | acende curvas de nível no chão e lê alturas |
| Estaca | marca uma área, face por face |
| Runa da Planície | nivela |
| Runa do Vento | suaviza |
| Runa da Ladeira | faz uma rampa entre dois pontos |
| Runas do Broto e do Poço | puxam o chão e as paredes para fora, ou empurram para dentro |
| Runa do Musgo | repinta uma superfície com uma mistura de blocos |
| Runa do Rio | cava o leito de um rio, com ou sem água |
| Runa da Montanha | ergue uma montanha com cristas |
| Placa de Memória | copia, gira, espelha e cola uma construção, ou muda ela de lugar |
| Elo | liga o livro a uma rede do Applied Energistics 2, ou a um baú |

Para obra grande existe o **Monólito**: entregue um rascunho e ele trabalha sozinho, com a energia dele e os baús ou a rede que estiverem do lado.

## Como começar

1. Junte um livro e um fragmento de ametista: é o **Grimório do Aprendiz**. Use ele. É o guia: escolha o idioma e siga a primeira lista.
2. Quebre agregados de ametista já crescidos até cair uma **lasca de telurita**. A primeira acorda o seu livro, que vira o **grimório**, com o guia
   dentro.
3. Ponha páginas e ferramentas no livro, carregue (qualquer carregador de FE, ou uma lasca) e desenhe.

Teclas de fábrica, todas configuráveis: `G` abre e fecha o livro, segurar `G` abre a tela dele, `X` executa, `Z` desfaz, `R` muda o modo, `C`
apaga o rascunho.

## As quatro leis

1. **A terra não nasce nem some, só muda de lugar.** Sem material, a obra para.
2. **Toda forma pede força.** Cada bloco custa energia.
3. **O que tem dono não se move.** Baú, máquina, gerador de monstro, rocha-mãe e terreno protegido ficam.
4. **O que a terra dá, ela dá de novo.** Todo ingrediente tem farm.

## Funciona com

Tudo opcional: **Applied Energistics 2** (estoque, e fabricação do que falta), cartas do **AE Infinity Booster**, **Applied Flux** (energia da rede),
**JEI**, **Curios**. As construções são salvas em `.nbt` comum na pasta `schematics`, a mesma do Create. Terreno protegido é respeitado pelos
eventos de quebrar e colocar do próprio Forge.

O mod precisa estar no servidor e no cliente. Preços, tamanhos e velocidades ficam na configuração do servidor; quantidade de efeitos, movimento das mãos, sons e luz
constante (sem piscar) ficam na do cliente.

## Idiomas

Inglês, português do Brasil, alemão, espanhol, francês, polonês, russo, japonês, chinês simplificado e coreano. Os dois primeiros foram escritos
com cuidado e são a referência; os outros são traduções, e correção de quem fala a língua é muito bem-vinda
(`src/main/resources/assets/runo/lang`). Um pacote de recursos que traga outro `lang/<código>.json` para o Runo faz o idioma aparecer no livro.

## Compilar

```sh
./gradlew build               # o arquivo sai em build/libs
./gradlew runGameTestServer   # as quatro leis, conferidas num servidor de verdade
./gradlew runPlaytest         # um robô joga o mod com teclado e mouse e salva imagens
```

Precisa do Java 17. `runPlaytest -Pscenario=plain,move` joga só essas cenas; as imagens vão para `run-playtest/playtest`.
Texturas, modelos e textos são escritos pelos programas de `tools/`.

## Como foi feito

O código, os textos e a arte deste mod foram feitos com IA (Claude, da Anthropic), a partir das ideias, das escolhas e da direção de uma pessoa que
joga. Está escrito aqui para ninguém precisar adivinhar.

O Runo não tem código de outros mods, mas aprendeu com o que eles fazem: WorldEdit, FastAsyncWorldEdit, VoxelSniper, Litematica, Building
Gadgets 2 e Create. Obrigado.

## Licença

[GPL-3.0-or-later](LICENSE). Use, mude, ponha em qualquer modpack. Se distribuir uma versão modificada, compartilhe o código dela com a mesma
licença.
