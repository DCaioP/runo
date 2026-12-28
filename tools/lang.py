#!/usr/bin/env python3
"""The words of the mod, side by side in English and Brazilian Portuguese. Writes assets/telurica/lang."""
import json, os
OUT = os.path.join(os.path.dirname(os.path.abspath(__file__)), '..', 'src', 'main', 'resources', 'assets', 'telurica', 'lang')
W = {}


def w(key, en, pt): W[key] = (en, pt)


# ---- things
for k, en, pt in [
    ('item.telurica.telurite_shard', 'Telurite Shard', 'Lasca de Telurita'),
    ('item.telurica.grimoire', 'Grimoire', 'Grimório'), ('item.telurica.grimoire_diamond', 'Diamond Grimoire', 'Grimório de Diamante'), ('item.telurica.grimoire_netherite', 'Netherite Grimoire', 'Grimório de Netherite'),
    ('item.telurica.plumb', 'Plumb', 'Prumo'), ('item.telurica.stake', 'Stake', 'Estaca'),
    ('item.telurica.rune_plain', 'Rune of the Plain', 'Runa Planície'), ('item.telurica.rune_wind', 'Rune of the Wind', 'Runa Vento'), ('item.telurica.rune_slope', 'Rune of the Slope', 'Runa Ladeira'),
    ('item.telurica.rune_sprout', 'Rune of the Sprout', 'Runa Broto'), ('item.telurica.rune_well', 'Rune of the Well', 'Runa Poço'), ('item.telurica.rune_moss', 'Rune of the Moss', 'Runa Musgo'),
    ('item.telurica.rune_river', 'Rune of the River', 'Runa Rio'), ('item.telurica.rune_mountain', 'Rune of the Mountain', 'Runa Montanha'),
    ('item.telurica.memory_plate', 'Memory Plate', 'Placa de Memória'), ('item.telurica.link', 'Link', 'Elo'), ('item.telurica.heart_of_the_mountain', 'Heart of the Mountain', 'Coração da Montanha'),
    ('block.telurica.telurite_block', 'Block of Telurite', 'Bloco de Telurita'), ('block.telurica.telurite_nest', 'Telurite Nest', 'Ninho de Telurita'),
    ('block.telurica.small_telurite_bud', 'Small Telurite Bud', 'Broto Pequeno de Telurita'), ('block.telurica.medium_telurite_bud', 'Medium Telurite Bud', 'Broto Médio de Telurita'),
    ('block.telurica.large_telurite_bud', 'Large Telurite Bud', 'Broto Grande de Telurita'), ('block.telurica.telurite_cluster', 'Telurite Cluster', 'Aglomerado de Telurita'),
    ('block.telurica.monolith', 'Monolith', 'Monólito'),
]: w(k, en, pt)

# ---- tips
w('telurica.tip.owner', 'Written by %s', 'Escrito por %s')
w('telurica.tip.blank', 'Blank. It becomes yours the first time you hold it', 'Em branco. Vira seu na primeira vez que você o carregar')
w('telurica.tip.energy', '%s / %s FE', '%s / %s FE')
w('telurica.tip.float', 'Hit the air to let it float. Use it to open the pages', 'Bata no ar para ele flutuar. Use para abrir as páginas')
w('telurica.tip.shard', 'Use it to give %s FE to your grimoire', 'Use para dar %s FE ao seu grimório')

# ---- keys
w('key.categories.telurica', 'Telúrica', 'Telúrica')
w('key.telurica.book', 'Open or close the grimoire (sneak: put away)', 'Abrir ou fechar o grimório (agachando: guardar)')
w('key.telurica.pages', 'Grimoire screen', 'Tela do grimório')
w('key.telurica.execute', 'Do the work, or stop it', 'Executar a obra, ou parar')
w('key.telurica.undo', 'Undo', 'Desfazer')
w('key.telurica.mode', 'Rune mode, turn or mirror', 'Modo da runa, girar ou espelhar')
w('key.telurica.clear', 'Erase the draft', 'Apagar o rascunho')

# ---- pages: name on the bar and what the buttons do
P = {
    'plumb': (('Reads the land: contour lines and heights', 'Lê o terreno: curvas de nível e alturas'), ('Use: set the zero height', 'Usar: marcar a altura zero')),
    'stake': (('Marks an area', 'Marca uma área'), ('Use and drag: area   Hit and drag a face: adjust   Sneak and hit: remove', 'Usar e arrastar: área   Bater e arrastar uma face: ajustar   Agachar e bater: tirar')),
    'plain': (('Levels the land at the height you point at', 'Nivela na altura do bloco apontado'), ('Use: level   Scroll and sneak: brush size', 'Usar: nivelar   Roda e agachar: tamanho')),
    'wind': (('Smooths the land', 'Suaviza o terreno'), ('Hold use: smooth   Scroll and sneak: brush size', 'Segurar usar: suavizar   Roda e agachar: tamanho')),
    'slope': (('A ramp from one point to another', 'Rampa de um ponto a outro'), ('Use and drag: from here to there   Scroll and sneak: width', 'Usar e arrastar: daqui até lá   Roda e agachar: largura')),
    'sprout': (('Pulls the face you grab outwards', 'Puxa para fora a face que você pegar'), ('Hold use and pull: raise   Scroll and sneak: size', 'Segurar usar e puxar: erguer   Roda e agachar: tamanho')),
    'well': (('Pushes the face you grab inwards', 'Empurra para dentro a face que você pegar'), ('Hold use and push: sink   Scroll and sneak: size', 'Segurar usar e empurrar: afundar   Roda e agachar: tamanho')),
    'moss': (('Repaints the surface with a mix of blocks', 'Repinta a superfície com uma mistura de blocos'), ('Hit: pick a block   Use: paint   Sneak and hit: forget all', 'Bater: escolher bloco   Usar: pintar   Agachar e bater: esquecer todos')),
    'plate': (('Remembers a building', 'Guarda uma construção'), ('Hit: copy the area   Sneak and hit: take it to move   Use: place', 'Bater: copiar a área   Agachar e bater: levar embora   Usar: colocar')),
    'link': (('Ties the book to a network or a chest', 'Liga o livro a uma rede ou a um baú'), ('Use on a wireless access point or a chest', 'Usar num ponto de acesso sem fio ou num baú')),
    'river': (('Carves a river bed with natural banks', 'Cava um leito de rio com margem natural'), ('Use and drag: from here to there   Scroll and sneak: width', 'Usar e arrastar: daqui até lá   Roda e agachar: largura')),
    'mountain': (('Raises a weathered hill', 'Ergue um morro com cara de natureza'), ('Hold use and pull: raise   Scroll and sneak: size', 'Segurar usar e puxar: erguer   Roda e agachar: tamanho')),
}
for k, (d, h) in P.items():
    w(f'telurica.page.{k}', *d)
    w(f'telurica.hint.{k}', *h)
w('telurica.mode.river.water', 'with water', 'com água')
w('telurica.mode.river.dry', 'dry bed', 'leito seco')
w('telurica.mode.turn', 'turned %s°', 'girado %s°')
w('telurica.mode.mirror', 'mirrored', 'espelhado')
w('telurica.size', 'size %s', 'tamanho %s')
w('telurica.width', 'width %s', 'largura %s')
w('telurica.hud.empty_page', 'Empty page', 'Página vazia')
w('telurica.hud.no_pages', 'The book has no pages yet. Press %s to put runes in it', 'O livro ainda não tem páginas. Aperte %s para pôr runas nele')
w('telurica.hud.execute', '%s work', '%s executar')
w('telurica.hud.stop', '%s stop', '%s parar')
w('telurica.hud.undo', '%s undo', '%s desfazer')
w('telurica.hud.clear', '%s erase', '%s apagar')
w('telurica.hud.mode', '%s mode', '%s modo')
w('telurica.hud.pages', '%s pages', '%s páginas')
w('telurica.hud.close', '%s close', '%s fechar')
w('telurica.hud.height', 'height %s', 'altura %s')
w('telurica.hud.area', '%s × %s × %s', '%s × %s × %s')
w('telurica.hud.depth', 'depth %s', 'fundura %s')
w('telurica.hud.pull', '%s blocks', '%s blocos')
w('telurica.hud.working', 'Working: %s%%', 'Trabalhando: %s%%')
w('telurica.bill.loose', 'Any earth or rock, buried', 'Qualquer terra ou pedra, enterrada')
w('telurica.bill.cuts', '%s cut', '%s saem')
w('telurica.bill.fills', '%s placed', '%s entram')
w('telurica.bill.moves', '%s moved', '%s mudam')
w('telurica.bill.missing', '%s missing', 'faltam %s')
w('telurica.bill.ok', 'All here', 'Tem tudo')
w('telurica.bill.blocked', '%s will stay as they are', '%s vão ficar como estão')

# ---- what the book says
SAY = {
    'not_yours': ('These pages are blank to you', 'Para você, estas páginas estão em branco'),
    'new_chapter': ('The diary wrote a new chapter: %s', 'O diário escreveu um capítulo novo: %s'),
    'awakened': ('The shard sang, and a book answered. Hit the air with it', 'A lasca cantou e um livro respondeu. Bata no ar com ele'),
    'unlinked': ('The link was undone', 'O elo foi desfeito'),
    'no_palette': ('Hit a block first, to choose what to paint with', 'Bata num bloco antes, para escolher com o que pintar'),
    'two_drafts': ('The book already keeps two drafts. Finish or erase one', 'O livro já guarda dois rascunhos. Termine ou apague um'),
    'owned': ('What has an owner does not move', 'O que tem dono não se move'),
    'nothing': ('It is already the way this rune would leave it', 'Já está do jeito que essa runa deixaria'),
    'too_wide': ('Too wide for this cover: up to %s × %s', 'Largo demais para esta capa: até %s × %s'),
    'too_many': ('Too many blocks for this cover: up to %s', 'Blocos demais para esta capa: até %s'),
    'some_owned': ('%s blocks have an owner and stay', '%s blocos têm dono e ficam'),
    'cleared': ('Draft erased. Nothing was spent', 'Rascunho apagado. Nada foi gasto'),
    'no_selection': ('Mark an area with the Stake first', 'Marque uma área com a Estaca antes'),
    'empty_plan': ('There is nothing to remember here', 'Não há nada para guardar aqui'),
    'copied': ('Remembered: %s blocks', 'Guardado: %s blocos'),
    'taken': ('Ready to move: %s blocks. Point at the new place', 'Pronto para mudar: %s blocos. Aponte o lugar novo'),
    'skipped': ('Left behind: %s', 'Ficam para trás: %s'),
    'bad_palette': ('This block cannot be used to paint', 'Esse bloco não serve para pintar'),
    'picked': ('Painting with %s', 'Pintando com %s'), 'unpicked': ('No longer painting with %s', 'Não pinta mais com %s'),
    'bad_link': ('Point at a wireless access point or a chest', 'Aponte um ponto de acesso sem fio ou um baú'),
    'linked_network': ('Tied to the network', 'Ligado à rede'), 'linked_chest': ('Tied to the chest', 'Ligado ao baú'),
    'no_plan': ('Nothing remembered yet. Hit to copy the marked area', 'Nada guardado ainda. Bata para copiar a área marcada'),
    'overlap': ('The new place overlaps the old one. Move it a bit farther', 'O lugar novo encosta no antigo. Leve um pouco mais longe'),
    'one_move': ('One move at a time in each draft', 'Uma mudança por vez em cada rascunho'),
    'will_move': ('Drawn. The building goes when you do the work', 'Desenhado. A construção vai quando você executar'), 'pasted': ('Drawn', 'Desenhado'),
    'imported': ('Plan read: %s blocks', 'Planta lida: %s blocos'), 'import_failed': ('This file could not be read', 'Não deu para ler esse arquivo'), 'exported': ('Saved as %s', 'Salvo como %s'),
    'no_draft': ('There is no draft around here', 'Não há rascunho por perto'), 'started': ('The land is listening', 'A terra está ouvindo'),
    'monolith_busy': ('The monolith is already working', 'O Monólito já está trabalhando'), 'no_draft_monolith': ('No draft near enough to this monolith', 'Nenhum rascunho perto o bastante deste Monólito'),
    'monolith_too_wide': ('Too wide for this monolith: up to %s × %s', 'Largo demais para este Monólito: até %s × %s'), 'delivered': ('The monolith took the draft', 'O Monólito ficou com o rascunho'),
    'done': ('Done: %s cut, %s placed', 'Pronto: %s cortados, %s colocados'), 'done_moved': ('Done: %s cut, %s placed, %s moved', 'Pronto: %s cortados, %s colocados, %s mudados'),
    'undone': ('The land remembered. The blocks came back, the energy did not', 'A terra lembrou. Os blocos voltaram, a energia não'),
    'left': ('Left as they were:', 'Ficaram como estavam:'),
    'no_material': ('Out of %s. The land does not work on credit', 'Acabou: %s. A terra não vende fiado'), 'no_energy': ('Out of energy. The land does not work on credit', 'Acabou a energia. A terra não vende fiado'),
    'no_room': ('Nowhere to keep what is cut. Make room and go on', 'Não há onde guardar o que é cortado. Abra espaço e continue'), 'no_tool': ('No tool in the book can break this. The rest is saved', 'Nenhuma ferramenta do livro quebra isso. O resto ficou salvo'),
    'away': ('Too far from the work. The rest is saved', 'Longe demais da obra. O resto ficou salvo'), 'stopped': ('Stopped. The rest is saved', 'Parou. O resto ficou salvo'),
    'busy': ('Wait for the work to finish', 'Espere a obra terminar'), 'nothing_to_undo': ('Nothing to undo', 'Nada para desfazer'), 'stroke_undone': ('Stroke undone', 'Traço desfeito'),
    'other_dimension': ('That was done in another dimension', 'Isso foi feito em outra dimensão'), 'undoing': ('The land is remembering', 'A terra está lembrando'),
    'no_network': ('The book is not tied to a network in reach', 'O livro não está ligado a uma rede ao alcance'), 'ordered': ('Asked the network for %s kinds of block', 'Pedi à rede %s tipos de bloco'),
    'cannot_order': ('The network has no pattern for what is missing', 'A rede não tem receita para o que falta'), 'crafting': ('The network is crafting %s', 'A rede está fabricando %s'), 'craft_failed': ('The network could not craft %s', 'A rede não conseguiu fabricar %s'),
}
for k, v in SAY.items(): w('telurica.say.' + k, *v)
for k, en, pt in [('owned', '%s with an owner', '%s com dono'), ('protected', '%s protected', '%s protegidos'), ('no_item', '%s without an item', '%s sem item'), ('no_support', '%s without support', '%s sem apoio')]: w('telurica.skip.' + k, en, pt)

# ---- screens
for k, en, pt in [
    ('title', 'Grimoire', 'Grimório'), ('tab.pages', 'Pages', 'Páginas'), ('tab.draft', 'Drafts', 'Rascunhos'), ('tab.diary', 'Diary', 'Diário'), ('tab.plans', 'Plans', 'Plantas'),
    ('bar', 'Page bar', 'Barra de páginas'), ('margin', 'Margin', 'Margem'), ('margin.tip', 'Pages here work without being on the bar. A good place for the Link', 'Páginas aqui funcionam sem estar na barra. Bom lugar para o Elo'),
    ('tools', 'Tools', 'Ferramentas'), ('tools.auto', 'The book picks the right one', 'O livro escolhe a certa'), ('tools.locked', 'Always this one', 'Sempre esta'), ('tools.lock', 'Click the lock to always use this one', 'Clique no cadeado para usar sempre esta'),
    ('link.none', 'No link', 'Sem elo'), ('link.at', 'Tied to %s, %s, %s', 'Ligado em %s, %s, %s'), ('link.undo', 'Untie', 'Desligar'),
    ('draft.none', 'No draft around here. Open the book, pick a rune and draw', 'Nenhum rascunho por perto. Abra o livro, escolha uma runa e desenhe'), ('draft.slot', 'Draft %s', 'Rascunho %s'), ('draft.empty', 'free', 'livre'), ('draft.here', 'here', 'aqui'),
    ('draft.away', '%s blocks away', 'a %s blocos'), ('draft.elsewhere', 'in another dimension', 'em outra dimensão'), ('execute', 'Do the work', 'Executar'), ('stop', 'Stop', 'Parar'), ('order', 'Craft what is missing', 'Fabricar o que falta'), ('erase', 'Erase', 'Apagar'), ('undo', 'Undo', 'Desfazer'),
    ('bill.head', 'Need', 'Precisa'), ('bill.cut', 'From the cut', 'Do corte'), ('bill.bag', 'Bag', 'Mochila'), ('bill.network', 'Network', 'Rede'), ('energy', 'Energy', 'Energia'),
    ('plans.save', 'Save this plan', 'Salvar esta planta'), ('plans.none', 'No plan remembered', 'Nenhuma planta guardada'), ('plans.size', '%s × %s × %s, %s blocks', '%s × %s × %s, %s blocos'), ('plans.files', 'Schematics folder', 'Pasta schematics'), ('plans.nofiles', 'No files yet', 'Nenhum arquivo ainda'),
    ('plans.move', 'Being moved', 'De mudança'), ('plans.name', 'Name', 'Nome'), ('locked', 'Blank for now', 'Em branco por enquanto'), ('locked.hint', 'The book only writes what you already understood', 'O livro só escreve o que você já entendeu'),
    ('monolith.idle', 'Open your grimoire and touch the stone to hand over a draft', 'Abra o grimório e toque na pedra para entregar um rascunho'), ('monolith.working', 'Working: %s%%', 'Trabalhando: %s%%'), ('monolith.side', 'Drafts up to %s × %s', 'Rascunhos até %s × %s'),
    ('monolith.tools', 'Empty: uses the tools of the grimoire', 'Vazio: usa as ferramentas do grimório'), ('monolith.heart', 'Heart of the Mountain', 'Coração da Montanha'),
]: w('telurica.screen.' + k, en, pt)
for k, en, pt in [('working', 'Working', 'Trabalhando'), ('no_material', 'Waiting for blocks', 'Esperando blocos'), ('no_energy', 'Waiting for energy', 'Esperando energia'), ('no_room', 'No room for what is cut', 'Sem espaço para o que sai'), ('no_tool', 'No tool for this block', 'Sem ferramenta para esse bloco'), ('away', 'The place is not loaded', 'O lugar não está carregado')]: w('telurica.status.' + k, en, pt)

# ---- the diary: quote, story, and how things work
CH = [
    ('hum', 'The Hum', 'O zumbido', 'root',
     'I put my ear to the amethyst and it answered. Ilara laughed. She said it was not the amethyst, it was what lives inside it.', 'Encostei o ouvido na ametista e ela respondeu. Ilara riu. Disse que não era a ametista, era o que mora dentro dela.',
     ['Long before you, a people lived here who did not build on top of the land. They came to terms with it. They were the Runo.', 'They found that the ground has memory. Every hill remembers the shape it had, and can be talked into another. What lets you hear it is telurite, a golden crystal hidden in amethyst.', 'Each Runo had a book. It woke up blank, and only wrote what its owner had already understood.'],
     ['Muito antes de você, viveu aqui um povo que não construía em cima da terra. Eles combinavam com ela. Eram os Runo.', 'Eles descobriram que o chão tem memória. Todo morro lembra a forma que já teve e pode ser convencido a ter outra. Quem deixa escutar é a telurita, um cristal dourado escondido na ametista.', 'Cada Runo tinha um livro. Ele acordava em branco e só escrevia o que o dono já tinha entendido.'],
     ['Full amethyst clusters hide a shard, once in eight.', 'Hit the air with the book in your hand and it floats beside you, open. Hold it in the other hand and it opens there.', 'While it is open, 1 to 9 and the wheel turn its pages instead of your hotbar.', 'It is a battery: any charger fills it, and so do shards.'],
     ['Um aglomerado crescido de ametista esconde uma lasca, uma vez em oito.', 'Bata no ar com o livro na mão e ele flutua aberto ao seu lado. Na outra mão, ele abre ali mesmo.', 'Enquanto está aberto, 1 a 9 e a roda do mouse viram as páginas em vez da sua barra.', 'Ele é uma bateria: qualquer carregador enche, e lascas também.'], ['telurite_shard', 'grimoire']),
    ('listen', 'Listen First', 'Escutar antes de mexer', 'listen',
     'My book stayed blank for a year. Ilara said it only writes what I have already understood.', 'Meu livro ficou em branco por um ano. Ilara disse que ele só escreve o que eu já entendi.',
     ['The four laws of the Runo. Earth is not born and does not vanish, it only changes place. Every shape asks for strength. What has an owner does not move. What the land gives, it gives again.'],
     ['As quatro leis dos Runo. A terra não nasce nem some, só muda de lugar. Toda forma pede força. O que tem dono não se move. O que a terra dá, ela dá de novo.'],
     ['The Plumb lights up the shape of the ground. The Stake marks an area.', 'Put them in the book: right click it, or press the pages key.', 'Neither costs energy.'],
     ['O Prumo acende a forma do terreno. A Estaca marca uma área.', 'Coloque os dois no livro: use-o, ou aperte a tecla das páginas.', 'Nenhum dos dois custa energia.'], ['plumb', 'stake']),
    ('talk', 'The First Talk', 'A primeira conversa', 'first_rune',
     'The land took my shovel. And gave back every handful I dug.', 'A terra aceitou a minha pá. E devolveu cada punhado que tirei.',
     ['For generations they kept the laws, and the land obeyed. They opened valleys and settled cities.'],
     ['Por gerações eles seguiram as leis, e a terra obedeceu. Abriram vales e assentaram cidades.'],
     ['Every rune is a page and a way to shape the ground. You draw first, for free: red leaves, blue comes in.', 'When you do the work, the tools kept in the book break, your stock fills and your energy pays.', 'Buried blocks can be any earth or rock you have. Cut earth goes to where it is needed.', 'A Telurite Nest makes shards wherever you put it. Any machine that breaks blocks can harvest it.'],
     ['Cada runa é uma página e um jeito de moldar o chão. Você desenha antes, de graça: vermelho sai, azul entra.', 'Na hora da obra, as ferramentas guardadas no livro quebram, o seu estoque preenche e a sua energia paga.', 'O que fica enterrado pode ser qualquer terra ou pedra que você tenha. A terra cortada vai para onde falta.', 'O Ninho de Telurita dá lascas onde você quiser. Qualquer máquina que quebra bloco colhe.'], ['rune_plain', 'rune_wind', 'rune_slope', 'rune_sprout', 'rune_well', 'rune_moss', 'telurite_nest']),
    ('memory', 'The Ground Remembers', 'O chão lembra', 'first_work',
     "We moved my mother's house to the other side of the river. The soup did not spill.", 'Mudamos a casa da minha mãe para o outro lado do rio. A sopa não derramou.',
     ['If the ground keeps the shape of things, you can ask for that shape somewhere else.'], ['Se o chão guarda a forma das coisas, dá para pedir essa forma em outro lugar.'],
     ['Mark a building with the Stake and copy it with the Memory Plate. Each copy costs its blocks. Moving costs only energy.', 'Chests and machines stay where they are.', 'The Link ties the book to a wireless access point or a chest: the bill then counts all your stock.', 'Plans can be saved to the schematics folder, the same one Create uses.'],
     ['Marque uma construção com a Estaca e copie com a Placa de Memória. Cada cópia custa os blocos dela. Mudar custa só energia.', 'Baús e máquinas ficam onde estão.', 'O Elo liga o livro a um ponto de acesso sem fio ou a um baú: a conta passa a ver o seu estoque inteiro.', 'As plantas podem ser salvas na pasta schematics, a mesma que o Create usa.'], ['memory_plate', 'link']),
    ('great', 'The Great Work', 'A obra grande', 'linked',
     'Ten of us turned the rings, and still we were short of arms.', 'Dez de nós giravam os anéis, e ainda assim faltava braço.',
     ['Until Ilara, the best of them, wanted a mountain. There was not earth enough, nor strength to pay for it. She raised it anyway.', 'The land collected. All that was missing was torn from under the city. That is why there are empty halls deep in the world, and broken dungeons with nobody in them.'],
     ['Até que Ilara, a melhor deles, quis uma montanha. Não havia terra que bastasse nem força que pagasse. Ela ergueu assim mesmo.', 'A terra cobrou. Tudo que faltou foi arrancado de baixo da cidade. É por isso que há salões vazios no fundo do mundo e masmorras quebradas sem ninguém dentro.'],
     ['The Monolith does the work by itself. Give it power, put chests around it, open your book and touch it to hand over a draft.', 'It keeps working when you leave, and waits when something is missing.'],
     ['O Monólito faz a obra sozinho. Dê energia, ponha baús em volta, abra o livro e toque nele para entregar um rascunho.', 'Ele continua quando você sai, e espera quando falta alguma coisa.'], ['monolith']),
    ('mountain', "Ilara's Mountain", 'A montanha de Ilara', 'delivered',
     'If someone can ever pay, finish what she started.', 'Se alguém um dia puder pagar, termine o que ela começou.',
     ['Only one book was left whole, the one of Tomé, her apprentice. It is the one in your hands. You have what the Runo never had: generators.'],
     ['Só um livro ficou inteiro, o de Tomé, o aprendiz dela. É o que está com você. Você tem uma coisa que os Runo nunca tiveram: geradores.'],
     ['Raise a mountain of %s blocks in a single draft of the Rune of the Mountain, paying for every one.', 'The Heart of the Mountain makes a Monolith four times wider and three times faster.'],
     ['Erga uma montanha de %s blocos num só rascunho da Runa Montanha, pagando cada um.', 'O Coração da Montanha deixa o Monólito quatro vezes mais largo e três vezes mais rápido.'], ['rune_river', 'rune_mountain', 'heart_of_the_mountain']),
]
for key, en, pt, adv, qe, qp, se, sp, he, hp, items in CH:
    b = f'telurica.diary.{key}'
    w(b, en, pt)
    w(b + '.quote', qe, qp)
    for n, (x, y) in enumerate(zip(se, sp)): w(f'{b}.story.{n}', x, y)
    for n, (x, y) in enumerate(zip(he, hp)): w(f'{b}.how.{n}', x, y)

for k, en, pt, de, dp in [
    ('root', 'The Hum', 'O zumbido', 'Find a telurite shard inside amethyst', 'Encontre uma lasca de telurita dentro da ametista'),
    ('book_awake', 'It Answered', 'Ele respondeu', 'Let the grimoire float beside you', 'Deixe o grimório flutuar ao seu lado'),
    ('listen', 'Listen First', 'Escutar antes de mexer', 'Make a Plumb or a Stake', 'Faça um Prumo ou uma Estaca'),
    ('first_rune', 'A New Page', 'Página nova', 'Carve your first rune', 'Entalhe a sua primeira runa'),
    ('first_draft', 'Drawing Is Free', 'Desenhar é de graça', 'Draw a draft over the land', 'Desenhe um rascunho sobre o terreno'),
    ('first_work', 'The First Talk', 'A primeira conversa', 'Finish a work', 'Termine uma obra'),
    ('nest', 'It Grows Back', 'Ela nasce de novo', 'Make a Telurite Nest', 'Faça um Ninho de Telurita'),
    ('remembered', 'The Ground Remembers', 'O chão lembra', 'Keep a building in the Memory Plate', 'Guarde uma construção na Placa de Memória'),
    ('linked', 'All of Your Stock', 'O estoque inteiro', 'Tie the grimoire to a network or a chest', 'Ligue o grimório a uma rede ou a um baú'),
    ('monolith', 'Ten Pairs of Arms', 'Dez pares de braços', 'Build a Monolith', 'Construa um Monólito'),
    ('delivered', 'The Great Work', 'A obra grande', 'Hand a draft over to a Monolith', 'Entregue um rascunho a um Monólito'),
    ('heart', 'It Beats', 'Ele bate', 'Make a Heart of the Mountain', 'Faça um Coração da Montanha'),
    ('debt_settled', 'Debt Settled', 'Dívida quitada', "Raise Ilara's mountain, paying for every block", 'Erga a montanha de Ilara pagando cada bloco'),
]:
    w(f'advancement.telurica.{k}', en, pt)
    w(f'advancement.telurica.{k}.desc', de, dp)

for k, en, pt in [
    ('grimoire.open', 'Grimoire opens', 'Grimório abre'), ('grimoire.close', 'Grimoire closes', 'Grimório fecha'), ('grimoire.float', 'Grimoire floats', 'Grimório flutua'), ('grimoire.page', 'Page turns', 'Página vira'), ('grimoire.awaken', 'Grimoire awakens', 'Grimório acorda'),
    ('grimoire.draw', 'Rune draws', 'Runa desenha'), ('grimoire.stake', 'Stake sets', 'Estaca finca'), ('grimoire.copy', 'Ground remembers', 'Chão lembra'), ('grimoire.link', 'Link closes', 'Elo fecha'), ('grimoire.charge', 'Grimoire charges', 'Grimório carrega'),
    ('work.start', 'Land listens', 'Terra escuta'), ('work.finish', 'Work ends', 'Obra termina'), ('work.fail', 'Land refuses', 'Terra recusa'), ('work.cut', 'Earth loosens', 'Terra se solta'), ('work.land', 'Earth settles', 'Terra assenta'), ('work.lift', 'Building rises', 'Construção sobe'),
    ('work.let_down', 'Building lands', 'Construção pousa'), ('monolith.hum', 'Monolith hums', 'Monólito zumbe'), ('geode.hum', 'Geode hums', 'Geodo zumbe'), ('story.debt_settled', 'A debt is settled', 'Uma dívida é quitada'),
]: w('subtitles.telurica.' + k, en, pt)

os.makedirs(OUT, exist_ok=True)
for n, name in enumerate(('en_us', 'pt_br')):
    with open(os.path.join(OUT, name + '.json'), 'w', encoding='utf-8') as f:
        json.dump({k: v[n] for k, v in W.items()}, f, ensure_ascii=False, indent=2)
        f.write('\n')
with open(os.path.join(OUT, '..', 'diary.json'), 'w', encoding='utf-8') as f:
    json.dump([{'id': c[0], 'advancement': 'telurica:' + c[3], 'story': len(c[6]), 'how': len(c[8]), 'items': ['telurica:' + x for x in c[10]]} for c in CH], f, indent=2)
print(len(W), 'words')
