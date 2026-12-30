#!/usr/bin/env python3
"""The words of the mod, side by side in English and Brazilian Portuguese. Writes assets/runo/lang, diary.json and guide.json, and checks the other
languages, which are kept by hand in the same folder: same keys, same %s and same {names}."""
import json, os, re, sys
OUT = os.path.join(os.path.dirname(os.path.abspath(__file__)), '..', 'src', 'main', 'resources', 'assets', 'runo', 'lang')
W = {}


def w(key, en, pt):
    assert key not in W, f'{key} is taken: "{W[key][0]}"'
    W[key] = (en, pt)


# ---- things
for k, en, pt in [
    ('item.runo.telurite_shard', 'Telurite Shard', 'Lasca de Telurita'),
    ('item.runo.apprentice_grimoire', "Apprentice's Grimoire", 'Grimório do Aprendiz'), ('item.runo.grimoire', 'Grimoire', 'Grimório'), ('item.runo.grimoire_diamond', 'Diamond Grimoire', 'Grimório de Diamante'), ('item.runo.grimoire_netherite', 'Netherite Grimoire', 'Grimório de Netherita'),
    ('item.runo.plumb', 'Plumb', 'Prumo'), ('item.runo.stake', 'Stake', 'Estaca'),
    ('item.runo.rune_plain', 'Rune of the Plain', 'Runa da Planície'), ('item.runo.rune_wind', 'Rune of the Wind', 'Runa do Vento'), ('item.runo.rune_slope', 'Rune of the Slope', 'Runa da Ladeira'),
    ('item.runo.rune_sprout', 'Rune of the Sprout', 'Runa do Broto'), ('item.runo.rune_well', 'Rune of the Well', 'Runa do Poço'), ('item.runo.rune_moss', 'Rune of the Moss', 'Runa do Musgo'),
    ('item.runo.rune_river', 'Rune of the River', 'Runa do Rio'), ('item.runo.rune_mountain', 'Rune of the Mountain', 'Runa da Montanha'), ('item.runo.rune_pebble', 'Rune of the Pebble', 'Runa do Seixo'), ('item.runo.rune_compass', 'Rune of the Compass', 'Runa do Compasso'), ('item.runo.rune_trail', 'Rune of the Trail', 'Runa da Trilha'), ('item.runo.rune_seed', 'Rune of the Seed', 'Runa da Semente'), ('item.runo.rune_rain', 'Rune of the Rain', 'Runa da Chuva'), ('item.runo.rune_tide', 'Rune of the Tide', 'Runa da Maré'), ('item.runo.telurite_hourglass', 'Telurite Hourglass', 'Ampulheta de Telurita'),
    ('item.runo.memory_plate', 'Memory Plate', 'Placa de Memória'), ('item.runo.link', 'Link', 'Elo'), ('item.runo.telurite_plume', 'Telurite Plume', 'Pluma de Telurita'), ('item.runo.heart_of_the_mountain', 'Heart of the Mountain', 'Coração da Montanha'),
    ('block.runo.telurite_block', 'Block of Telurite', 'Bloco de Telurita'), ('block.runo.telurite_nest', 'Telurite Nest', 'Ninho de Telurita'),
    ('block.runo.small_telurite_bud', 'Small Telurite Bud', 'Cristal de Telurita Pequeno'), ('block.runo.medium_telurite_bud', 'Medium Telurite Bud', 'Cristal de Telurita Médio'),
    ('block.runo.large_telurite_bud', 'Large Telurite Bud', 'Cristal de Telurita Grande'), ('block.runo.telurite_cluster', 'Telurite Cluster', 'Agregado de Telurita'),
    ('block.runo.monolith', 'Monolith', 'Monólito'),
]: w(k, en, pt)

# ---- tips
w('runo.tip.owner', 'Written by %s', 'Escrito por %s')
w('runo.tip.blank', 'Blank. It becomes yours the first time you hold it', 'Em branco. Vira seu na primeira vez que você o carregar')
w('runo.tip.energy', '%s / %s FE', '%s / %s FE')
w('runo.tip.float', 'Hit the air to let it float. Use it to open the pages', 'Bata no ar para ele flutuar. Use para abrir as páginas')
w('runo.tip.pages', 'While it is open: %s to see its pages', 'Com ele aberto: %s para ver as páginas')
w('runo.tip.page', 'Goes on a page bar of the grimoire', 'Vai numa barra de páginas do grimório')
w('runo.tip.shard', 'Use it to give %s FE to your grimoire', 'Use para dar %s FE ao seu grimório')
w('runo.tip.shard.from', 'Found inside full grown amethyst clusters, about 1 in %s', 'Fica dentro dos agregados de ametista crescidos, mais ou menos 1 em cada %s')
w('runo.tip.apprentice', 'Use it to read the guide, in the language you prefer', 'Use para ler o guia, no idioma que você preferir')
w('runo.tip.apprentice.next', 'The first telurite shard you find wakes it up', 'A primeira lasca de telurita que você achar vai acordá-lo')

w('runo.tip.hourglass', 'Placing, painting and moving go %s%% faster with each one', 'Colocar, pintar e mover ficam %s%% mais rápidos com cada uma')
w('runo.tip.hourglass.not', 'Breaking is up to the tools', 'A quebra depende das ferramentas')
w('runo.tip.hourglass.most', 'Up to %s in each place for tools, in the grimoire or in a Monolith', 'Até %s em cada espaço de ferramenta, no grimório ou num Monólito')
w('runo.tip.plume', 'With the grimoire open, you fly', 'Com o grimório aberto, você voa')
w('runo.tip.plume.where', 'Takes one of the places in Tools. In the air, %s FE/s', 'Ocupa um espaço de Ferramentas. No ar, %s FE/s')

# ---- the spyglass, everything of it but the guide
w('item.runo.telurite_spyglass', 'Telurite Spyglass', 'Luneta de Telurita')
w('runo.tip.spyglass', 'With a block in your hand, you place it as far as you can see: %s blocks', 'Com um bloco na mão, você coloca até onde enxerga: %s blocos')
w('runo.tip.spyglass.where', 'A power: it takes a place among the tools of the grimoire. Each block costs %s FE', 'Um poder: ocupa um lugar entre as ferramentas do grimório. Cada bloco custa %s FE')
w('runo.hud.no_fit', 'does not fit here', 'não cabe aqui')
w('runo.say.guarded', 'That land is protected', 'Esse terreno é protegido')
w('subtitles.runo.grimoire.far', 'Block goes far', 'Bloco vai longe')
w('subtitles.runo.grimoire.far_back', 'Block comes back', 'Bloco volta')

# ---- keys
w('key.categories.runo', 'Runo', 'Runo')
w('key.runo.book', 'Open or close the grimoire (sneak: put away)', 'Abrir ou fechar o grimório (agachando: guardar)')
w('key.runo.leaves', 'Grimoire screen, while the book is open', 'Tela do grimório, com o livro aberto')
w('key.runo.blocks', 'Blocks of the drawing: see and change', 'Blocos do desenho: ver e trocar')
w('key.runo.bar', 'Other page bar', 'Outra barra de páginas')
w('key.runo.tools', 'Break blocks with the tools of the book', 'Quebrar blocos com as ferramentas do livro')
w('key.runo.execute', 'Do the work, or put it in the queue', 'Executar a obra, ou pôr na fila')
w('key.runo.cancel', 'Cancel the work that is going on', 'Cancelar a obra que está andando')
w('key.runo.undo', 'Undo', 'Desfazer')
w('key.runo.redo', 'Redo (Ctrl+Shift and the undo key always work)', 'Refazer (Ctrl+Shift e a tecla de desfazer sempre valem)')
w('key.runo.mode', 'Rune mode, turn or mirror', 'Modo da runa, girar ou espelhar')
w('key.runo.clear', 'Erase the draft', 'Apagar o rascunho')

# ---- pages: what each one is for
P = {
    'plumb': ('Reads the land, and holds a mirror up to it', 'Lê o terreno, e põe um espelho nele'),
    'stake': ('Marks an area', 'Marca uma área'),
    'plain': ('Levels the land at the height you point at', 'Nivela na altura do bloco apontado'),
    'wind': ('Smooths the land', 'Suaviza o terreno'),
    'slope': ('A ramp from one point to another', 'Rampa de um ponto a outro'),
    'sprout': ('Pulls the face you grab outwards', 'Puxa para fora a face que você pegar'),
    'well': ('Pushes the face you grab inwards', 'Empurra para dentro a face que você pegar'),
    'moss': ('Repaints the surface with a mix of blocks', 'Repinta a superfície com uma mistura de blocos'),
    'plate': ('Remembers a building', 'Guarda uma construção'),
    'link': ('Ties the book to a network or a chest', 'Liga o livro a uma rede ou a um baú'),
    'river': ('Carves a river bed with natural banks', 'Cava um leito de rio com margem natural'),
    'pebble': ('The brush to sculpt with: rounds, carves, adds or roughens, on any side', 'O pincel de lapidar: arredonda, tira, põe ou lasca, de qualquer lado'),
    'rain': ('Water carves the slopes and leaves the earth at the foot', 'A água cava as encostas e deixa a terra no pé'),
    'tide': ('Brings water to a height, or takes it away', 'Leva a água até uma altura, ou a tira dali'),
    'seed': ('Sows grass, flowers and saplings', 'Semeia mato, flores e mudas'),
    'trail': ('A trail that bends through every point', 'Uma trilha que faz curva por todos os pontos'),
    'compass': ('Builds shapes: walls, floors, towers, domes', 'Constrói formas: paredes, pisos, torres, cúpulas'),
    'mountain': ('Raises a weathered hill', 'Ergue um morro com cara de natureza'),
}
for k, d in P.items(): w(f'runo.page.{k}', *d)

# ---- what the hands do: the gesture beside it is a picture (Cue), so here is only what comes of it, in few words. No line may be cut in any language: the scene `keys_words` measures it
DO = {
    'measure': ('Measure from here', 'Medir a partir daqui'), 'mirror': ('Put up a mirror', 'Usar um espelho'), 'mirror_here': ('Put the mirror there', 'Pôr o espelho ali'),
    'mirror_off': ('Remove the mirror', 'Tirar o espelho'), 'same': ('The other side, too', 'O outro lado também'), 'quarters': ('Two mirrors', 'Dois espelhos'),
    'area': ('Mark an area', 'Marcar uma área'), 'whole': ('Whole house or tree', 'Casa, árvore inteira'), 'face': ('Move a face of it', 'Mover uma face'),
    'unmark': ('Take the area away', 'Tirar a área'), 'level': ('Level the land', 'Nivelar o terreno'), 'smooth': ('Smooth the land', 'Suavizar o terreno'),
    'ramp': ('Draw a ramp', 'Traçar uma rampa'), 'steps': ('Draw steps', 'Traçar degraus'), 'raise': ('Raise', 'Erguer'),
    'sink': ('Sink', 'Afundar'), 'by_one': ('Block by block', 'Bloco por bloco'), 'whole_face': ('The whole face', 'A face inteira'),
    'brush': ('Back to the brush', 'Voltar ao pincel'), 'size': ('Brush size', 'Tamanho do pincel'), 'width': ('How wide', 'Largura'),
    'pick': ('Pick a block', 'Escolher bloco'), 'paint': ('Paint', 'Pintar'), 'forget': ('Forget them all', 'Esquecer todos'),
    'list': ('Choose from a list', 'Escolher numa lista'), 'fade': ('First block to last', 'Do primeiro ao último'), 'blend': ('How much they mix', 'Quanto se misturam'),
    'copy': ('Copy the area', 'Copiar a área'), 'carry': ('Take it to move', 'Levar embora'), 'place': ('Put it there', 'Colocar ali'),
    'row': ('A row of them', 'Uma fileira'), 'gap': ('Space between them', 'Espaço entre elas'), 'turn': ('Turn it', 'Girar'),
    'flip': ('Mirror it', 'Espelhar'), 'sow_copies': ('Sow copies', 'Semear cópias'), 'tie': ('Tie chest, network', 'Ligar baú ou rede'),
    'tie_monolith': ('Tie a Monolith too', 'Ligar um Monólito'), 'river': ('Draw the river', 'Traçar o rio'), 'by_points': ('Point by point', 'Ponto por ponto'),
    'bend': ('Bend it there', 'Uma curva ali'), 'depth': ('How deep', 'Profundidade'), 'rain': ('Let it rain', 'Fazer chover'),
    'sculpt': ('Sculpt', 'Lapidar'), 'water': ('Water up to there', 'Água até ali'), 'lake_end': ('Draw where it ends', 'Traçar onde acaba'),
    'no_line': ('Take the line away', 'Tirar a linha'), 'sow': ('Sow', 'Semear'), 'pick_plant': ('Pick a plant', 'Escolher planta'),
    'cut': ('Cut the plants', 'Ceifar'), 'only_this': ('Cut only this kind', 'Só deste tipo'), 'any_plant': ('Cut any plant', 'Qualquer planta'),
    'post': ('Set a post', 'Fincar um poste'), 'freehand': ('Draw by hand', 'Desenhar à mão'), 'molds': ('Street, bridge, wall…', 'Rua, ponte, muro…'),
    'other_mold': ('Choose another', 'Escolher outro'), 'one_more': ('One more point', 'Mais um ponto'), 'one_here': ('One more point here', 'Mais um ponto aqui'),
    'done': ('Finish the line', 'Terminar a linha'), 'other_line': ('Go to the other line', 'Ir à outra linha'), 'loop': ('Close the loop', 'Fechar em laço'),
    'open': ('Open the loop', 'Abrir o laço'), 'between': ('A point in between', 'Um ponto no meio'), 'move': ('Move the point', 'Levar o ponto'),
    'height': ('Raise or lower it', 'Subir ou descer'), 'remove': ('Take the point away', 'Tirar o ponto'), 'last_back': ('Take back the last', 'Tirar o último'),
    'arch': ('Arch it, or let hang', 'Arquear ou pender'), 'tall': ('How tall', 'Altura'), 'thick': ('How thick', 'Grossura'),
    'hollow': ('Full or hollow', 'Cheia ou oca'), 'swell': ('Swell or sink', 'Estufar ou afundar'), 'shape': ('Draw the shape', 'Desenhar a forma'),
    'first_line': ('First line, by points', '1ª linha, por pontos'), 'line_once': ('The line at once', 'A linha de uma vez'), 'rub': ('Take some back', 'Apagar um pedaço'),
    'break': ('Break', 'Quebrar'), 'place_block': ('Place the block', 'Colocar o bloco'), 'take_block': ('Take that block', 'Pegar esse bloco'),
    'to_rune': ('Back to the rune', 'Voltar à runa'), 'to_runes': ('Back to the runes', 'Voltar às runas'), 'other_tool': ('Another tool', 'Outra ferramenta'),
    'far_place': ('Place from afar', 'Colocar de longe'), 'far_take': ('Take yours back', 'Tirar o seu'), 'stronger': ('Stronger', 'Mais forte'),
    'softer': ('Softer', 'Mais fraco'), 'open_book': ('Open the book', 'Abrir o livro'), 'to_hand': ('Block to the hand', 'Bloco para a mão'),
    'modes': ('modes', 'modos'), 'undo': ('undo', 'desfazer'), 'close': ('close', 'fechar'),
}
for k, v in DO.items(): w(f'runo.do.{k}', *v)
# the same gestures where there is only room for words
w('runo.cue.hold', 'hold %s', 'segurar %s')
w('runo.cue.drag', '%s and drag', '%s e arrastar')
w('runo.cue.last', 'on the last point', 'no último ponto')

w('runo.mode.brush', 'brush', 'pincel')
w('runo.mode.whole', 'whole face', 'face inteira')
w('runo.mode.pebble.0', 'polish', 'polir')
w('runo.mode.pebble.1', 'carve', 'tirar')
w('runo.mode.pebble.2', 'add', 'pôr')
w('runo.mode.pebble.3', 'roughen', 'lascar')
w('runo.mode.plumb.0', 'measure', 'medir')
w('runo.mode.plumb.1', 'mirror', 'espelho')
w('runo.mode.plumb.2', 'four corners', 'quatro cantos')
for i, (en, pt) in enumerate((('peak', 'pico'), ('range', 'serra'), ('mesa', 'mesa'), ('dune', 'duna'), ('crater', 'cratera'))): w(f'runo.mode.mountain.{i}', en, pt)
w('runo.mode.plain.0', 'one level', 'um nível')
w('runo.mode.plain.2', 'only cut', 'só cortar')
w('runo.mode.plain.3', 'only fill', 'só encher')
w('runo.mode.plain.1', 'steps of %s', 'degraus de %s')
w('runo.mode.moss.0', 'mixed', 'misturado')
w('runo.mode.moss.1', 'by height', 'por altura')
w('runo.mode.moss.2', 'by slope', 'por inclinação')
w('runo.mode.moss.3', 'one kind only', 'só um tipo')
w('runo.mode.moss.4', 'gradient', 'gradiente')
w('runo.mode.rain.0', 'drizzle', 'garoa')
w('runo.mode.rain.1', 'rain', 'chuva')
w('runo.mode.rain.2', 'storm', 'tempestade')
w('runo.mode.rain.3', 'landslide', 'deslizamento')
w('runo.mode.seed.0', 'here and there', 'aqui e ali')
w('runo.mode.seed.1', 'like a meadow', 'como no campo')
w('runo.mode.seed.2', 'close together', 'bem junto')
w('runo.mode.seed.3', 'cut the plants', 'ceifar as plantas')
w('runo.mode.seed.4', 'cut the trees too', 'ceifar com as árvores')
w('runo.mode.trail.0', 'on the ground', 'no chão')
w('runo.mode.trail.1', 'bridge', 'ponte')
w('runo.mode.trail.2', 'tunnel', 'túnel')
w('runo.mode.trail.3', 'path in half steps', 'caminho em meio degrau')
w('runo.mode.trail.4', 'bridge in half steps', 'ponte em meio degrau')
w('runo.mode.trail.molds', 'molds: street, bridge, wall…', 'moldes: rua, ponte, muralha…')
w('runo.mode.slope.0', 'ramp of earth', 'rampa de terra')
w('runo.mode.slope.1', 'half steps', 'meio degrau')
w('runo.mode.compass.0', 'line', 'linha')
w('runo.mode.compass.1', 'wall', 'parede')
w('runo.mode.compass.2', 'floor', 'piso')
w('runo.mode.compass.3', 'box', 'caixa')
w('runo.mode.compass.4', 'disc', 'disco')
w('runo.mode.compass.5', 'tower', 'torre')
w('runo.mode.compass.6', 'dome', 'cúpula')
w('runo.mode.compass.7', 'sphere', 'esfera')
w('runo.mode.compass.8', 'cone', 'cone')
w('runo.mode.compass.9', 'surface', 'superfície')
w('runo.hud.trail', '%s long', '%s de comprimento')
w('runo.hud.trail.piers', 'on piers', 'sobre pilares')
w('runo.hud.trail.arch', 'arch %s', 'arco %s')
w('runo.hud.trail.hangs', 'hangs %s', 'pende %s')
w('runo.hud.sheet.other', 'now the other line', 'agora a outra linha')
w('runo.hud.sheet.out', 'swells %s', 'estufa %s')
w('runo.hud.sheet.in', 'sinks %s', 'afunda %s')
w('runo.mode.line.blend', 'gradient along it', 'gradiente ao longo dela')
w('runo.mode.line.mixed', 'blocks mixed', 'blocos misturados')
w('runo.hud.mix', 'mix %s of %s', 'mistura %s de %s')
w('runo.hud.fade.few', 'pick two blocks or more', 'escolha dois blocos ou mais')
w('runo.mode.line.bent', 'curved', 'com curvas')
w('runo.mode.line.corner', 'straight, with corners', 'reta, com cantos')
w('runo.mode.line.dashed', 'in pieces', 'tracejada')
w('runo.mode.line.unbroken', 'in one piece', 'inteira')
w('runo.mode.line.loop', 'closed in a loop', 'fechada em laço')
w('runo.mode.line.open', 'open again', 'aberta de novo')
w('runo.hud.full', 'full', 'cheia')
w('runo.mode.hollow', 'hollow inside', 'oca por dentro')
w('runo.mode.full', 'full inside', 'cheia por dentro')
w('runo.hud.hollow', 'hollow', 'oca')
w('runo.hud.spared', 'hollow: saves %s blocks', 'oca: poupa %s blocos')
w('runo.hud.thick', 'hollow, wall of %s', 'oca, parede de %s')
w('runo.hud.wide', '%s thick', 'grossura %s')
w('runo.mode.wind', 'strength %s of %s', 'força %s de %s')
w('runo.mode.river.water', 'with water', 'com água')
w('runo.mode.river.dry', 'dry bed', 'leito seco')
w('runo.mode.tide.0', 'up to the brim', 'até a borda')
w('runo.mode.tide.1', 'with a wall', 'com barragem')
w('runo.mode.turn', 'turned %s°', 'girado %s°')
w('runo.mode.mirror', 'mirrored', 'espelhado')
w('runo.mode.grove.0', 'thick wood', 'bosque fechado')
w('runo.mode.grove.1', 'wood', 'bosque')
w('runo.mode.grove.2', 'open wood', 'bosque aberto')
w('runo.size', 'size %s', 'tamanho %s')
w('runo.width', 'width %s', 'largura %s')
w('runo.hud.empty_page', 'Empty page', 'Página vazia')
w('runo.hud.no_pages', 'The book has no pages yet. Press %s to put runes in it', 'O livro ainda não tem páginas. Aperte %s para pôr runas nele')
w('runo.hud.execute', '%s work', '%s executar')
w('runo.hud.enqueue', '%s to the queue', '%s pôr na fila')
w('runo.hud.cancel', '%s cancel', '%s cancelar')
w('runo.hud.queue', '+%s in the queue', '+%s na fila')
w('runo.hud.queue.lacks', '#%s: will lack %s', '#%s: vai faltar %s')
w('runo.hud.queue.tired', '#%s: will lack energy', '#%s: vai faltar energia')
w('runo.hud.queue.kept', 'Waits for one before it', 'Espera uma de antes')
w('runo.hud.undoing', 'Undoing: %s%%', 'Desfazendo: %s%%')
w('runo.hud.resume', '%s go on', '%s continuar')
w('runo.hud.halted', 'Stopped at %s%%', 'Obra parada em %s%%')
w('runo.hud.missing', 'Blocks missing: %s', 'Blocos faltando: %s')
w('runo.hud.missing.kinds', 'Blocks missing: %s, of %s kinds', 'Blocos faltando: %s, de %s tipos')
w('runo.hud.blocks', '%s see and change the blocks', '%s ver e trocar os blocos')
w('runo.hud.blocks.few', '%s blocks', '%s blocos')
w('runo.hud.blocks.lacks', '%s change it or leave it out', '%s trocar ou deixar de fora')
w('runo.hud.clear', '%s erase', '%s apagar')
w('runo.hud.only', 'only %s', 'só %s')
w('runo.said.mold', 'The trail now makes: %s', 'A trilha agora faz: %s')
w('runo.said.mold.plain', 'The trail is a plain path again', 'A trilha voltou a ser um caminho simples')
w('runo.said.tool', 'There is a tool in your hand. %s: back to the rune', 'Você está com uma ferramenta na mão. %s: voltar à runa')
w('runo.said.aside', 'The rune is put away. 1-9 or the wheel: back to it', 'A runa está guardada. 1-9 ou a roda: voltar a ela')
w('runo.said.empty', 'There is no rune in this place of the bar', 'Não há runa neste lugar da barra')
w('runo.hud.no_tools', 'No tools in the book', 'Sem ferramentas no livro')
w('runo.hud.creative', 'Creative', 'Criativo')
w('runo.hud.by_hand', 'by hand', 'à mão')
w('runo.hud.wield', 'by hand, no energy', 'à mão, sem energia')
w('runo.hud.wield.any', 'Best tool', 'Melhor ferramenta')
w('runo.hud.height', 'height %s', 'altura %s')
w('runo.hud.far', 'distance %s', 'distância %s')
w('runo.hud.area', '%s × %s × %s', '%s × %s × %s')
w('runo.hud.depth', 'depth %s', 'profundidade %s')
w('runo.hud.gap', 'gap %s', 'espaço %s')
w('runo.hud.pull', '%s blocks', '%s blocos')
w('runo.hud.all', 'click: all of it', 'clique: marcar tudo')
w('runo.hud.again', 'click: %s again', 'clique: %s de novo')
w('runo.hud.mirror.set', 'mirror here', 'espelho aqui')
w('runo.hud.mirror.off', 'take the mirror away', 'tirar o espelho')
w('runo.hud.tide.fill', 'water up to y %s', 'água até y %s')
w('runo.hud.tide.fall', 'water down to y %s', 'água desce até y %s')
w('runo.hud.tide.none', 'nothing holds water here', 'nada segura a água aqui')
w('runo.hud.tide.same', 'the water is already there', 'a água já está aí')
w('runo.hud.tide.gate', 'full to the brim', 'cheio até a borda')
w('runo.hud.tide.lake', 'lake %s × %s', 'lago %s × %s')
w('runo.hud.tide.fence', 'fence %s', 'cerca %s')
w('runo.hud.tide.wall', 'wall %s', 'barragem %s')
w('runo.hud.tide.far', 'the wall would be too long', 'a barragem ficaria grande demais')
w('runo.hud.tide.much', 'too much water for one drawing', 'é água demais para um desenho só')
w('runo.hud.tide.round', 'it runs into the sea: only this piece, radius %s', 'o lago dá no mar: só este pedaço, raio %s')
w('runo.hud.tide.strait', 'it runs into the sea: closed at the narrows', 'o lago dá no mar: fechado no estreito')
w('runo.hud.tide.line', 'closed along your line', 'fechado na sua linha')
w('runo.hud.tide.stakes', 'only between the stakes', 'só entre as estacas')
w('runo.hud.tide.loose', 'this line does not close it', 'essa linha não fecha o lago')
w('runo.hud.working', 'Working: %s%%', 'Trabalhando: %s%%')
w('runo.bill.loose', 'Any earth or rock', 'Qualquer terra ou pedra')
w('runo.bill.loose.why', 'It stays buried: any of these will do', 'Fica enterrado: qualquer um destes serve')
w('runo.bill.cuts', '%s cut', '%s saem')
w('runo.bill.fills', '%s placed', '%s entram')
w('runo.bill.moves', '%s moved', '%s mudam')
w('runo.bill.missing', '%s missing', 'faltam %s')
w('runo.bill.ok', 'All here', 'Tem tudo')
w('runo.bill.blocked', '%s will stay as they are', '%s vão ficar como estão')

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
    'too_many': ('Too many blocks for this cover: up to %s', 'Blocos demais para esta capa: até %s'), 'too_deep': ('Too big for this cover, even hollow: up to %s places, counting the empty ones', 'Grande demais para esta capa, mesmo oca: até %s lugares, contando os vazios'),
    'some_owned': ('%s blocks have an owner and stay', '%s blocos têm dono e ficam'),
    'cleared': ('Draft erased. Nothing was spent', 'Rascunho apagado. Nada foi gasto'),
    'no_selection': ('Mark an area with the Stake first', 'Marque uma área com a Estaca antes'),
    'empty_plan': ('There is nothing to remember here', 'Não há nada para guardar aqui'),
    'copied': ('Remembered: %s blocks', 'Guardado: %s blocos'),
    'taken': ('Ready to move: %s blocks. Point at the new place', 'Pronto para mudar: %s blocos. Aponte o lugar novo'),
    'skipped': ('Left behind: %s', 'Ficam para trás: %s'),
    'none_of': ('You have no %s', 'Você não tem %s'),
    'worn': ('%s is about to break. Repair it, or take another one', '%s está para quebrar. Conserte, ou pegue outra'),
    'bad_plant': ('That is not something to be sown', 'Isso não é coisa de semear'),
    'bad_palette': ('This block cannot be used to paint', 'Esse bloco não serve para pintar'),
    'picked': ('Chosen: %s', 'Escolhido: %s'), 'unpicked': ('No longer painting with %s', 'Não pinta mais com %s'),
    'swapped': ('%s blocks are now %s', '%s blocos agora são %s'), 'swapped_all': ('%s blocks are now %s and its family', '%s blocos agora são %s e a família'), 'goes_on': ('With that, the work goes on', 'Com isso, a obra continua'),
    'left_out': ('Left out: %1$s × %2$s', 'De fora: %1$s × %2$s'), 'left_out_along': ('Left out: %1$s × %2$s, and %3$s more that would have nothing to hold them', 'De fora: %1$s × %2$s, e mais %3$s que ficariam sem apoio'),
    'left_out_all': ('There was only %1$s in this drawing, so it is gone. %2$s brings it back', 'O desenho era só de %1$s, e sumiu. %2$s traz de volta'),
    'back_in': ('Back in the drawing: %1$s × %2$s', 'De volta ao desenho: %1$s × %2$s'), 'back_in_along': ('Back in the drawing: %1$s × %2$s, and %3$s more with them', 'De volta ao desenho: %1$s × %2$s, e mais %3$s junto'),
    'left_no_support': ('What would hold them is left out: %s cannot come back yet', 'O que segura eles está de fora: %s ainda não podem voltar'), 'left_out_end': ('Left out, as you asked: %s', 'Ficou de fora, como você pediu: %s'),
    'bad_link': ('Point at a chest, or at any block of a network', 'Aponte um baú ou qualquer bloco de uma rede'),
    'linked_far': ('Tied, but no wireless access point of that network reaches here', 'Ligado, mas nenhum ponto de acesso sem fio dessa rede alcança aqui'),
    'linked_page': ('The book knows the network. To use it, put the Link on a page bar', 'O livro já conhece a rede. Para usar, ponha o Elo numa barra de páginas'),
    'link_first': ('Tie the book first: use the Link on a network or a chest', 'Ligue o livro antes: use o Elo numa rede ou num baú'),
    'monolith_linked': ('The monolith is tied to the same place as the book', 'O Monólito está ligado ao mesmo lugar que o livro'), 'monolith_unlinked': ('The monolith is no longer tied', 'O Monólito não está mais ligado'),
    'monolith_far': ('Tied, but no wireless access point of that network reaches the monolith', 'Ligado, mas nenhum ponto de acesso sem fio dessa rede alcança o Monólito'),
    'linked_network': ('Tied to the network', 'Ligado à rede'), 'linked_chest': ('Tied to the chest', 'Ligado ao baú'),
    'no_plan': ('Nothing remembered yet. Hit to copy the marked area', 'Nada guardado ainda. Bata para copiar a área marcada'),
    'overlap': ('The new place overlaps the old one. Move it a bit farther', 'O lugar novo encosta no antigo. Leve um pouco mais longe'),
    'one_move': ('One move at a time in each draft', 'Uma mudança por vez em cada rascunho'),
    'will_move': ('Drawn. The building goes when you do the work', 'Desenhado. A construção vai quando você executar'), 'pasted': ('Drawn', 'Desenhado'), 'one_only': ('What was taken to be moved is only one', 'O que foi pego para mudar é um só'), 'pasted_many': ('%s drawn', '%s desenhadas'),
    'imported': ('Plan read: %s blocks', 'Planta lida: %s blocos'), 'import_failed': ('This file could not be read', 'Não deu para ler esse arquivo'), 'exported': ('Saved as %s', 'Salvo como %s'),
    'no_draft': ('There is no draft around here', 'Não há rascunho por perto'), 'started': ('The land is listening', 'A terra está ouvindo'),
    'monolith_busy': ('The monolith already holds %s drafts', 'O Monólito já está com %s rascunhos'), 'no_draft_monolith': ('No draft near enough to this monolith', 'Nenhum rascunho perto o bastante deste Monólito'),
    'monolith_too_wide': ('Too wide for this monolith: up to %s × %s', 'Largo demais para este Monólito: até %s × %s'), 'delivered': ('The monolith took the draft', 'O Monólito ficou com o rascunho'),
    'queued': ('The monolith took the draft. Ahead of it: %s', 'O Monólito ficou com o rascunho. Na frente dele: %s'),
    'done': ('Done: %s cut, %s placed', 'Pronto: %s cortados, %s colocados'), 'done_moved': ('Done: %s cut, %s placed, %s moved', 'Pronto: %s cortados, %s colocados, %s mudados'),
    'undone_free': ('The land remembered', 'A terra lembrou'),
    'undone': ('The land remembered. The blocks came back, the energy did not', 'A terra lembrou. Os blocos voltaram, a energia não'),
    'left': ('Left as they were:', 'Ficaram como estavam:'),
    'no_material': ('Out of %s. The land does not work on credit', 'Acabou: %s. A terra não vende fiado'), 'no_energy': ('Out of energy. The land does not work on credit', 'Acabou a energia. A terra não vende fiado'),
    'no_room': ('Nowhere to keep what is cut. Make room and it goes on', 'Não há onde guardar o que é cortado. Abra espaço e ela continua'), 'no_tool': ('No tool in the book can break this. The work waits', 'Nenhuma ferramenta do livro quebra isso. A obra espera'),
    'away': ('Too far from the work. It waits for you', 'Longe demais da obra. Ela espera você'), 'stopped': ('Stopped. The rest is saved', 'Parou. O resto ficou salvo'),
    'busy': ('Wait for the work to finish, or cancel it with {cancel}', 'Espere a obra terminar, ou cancele com {cancel}'),
    'queued_book': ('In the queue: number %s', 'Na fila: número %s'), 'queue_full': ('The book already has %s works to do. Let one finish', 'O livro já tem %s obras para fazer. Deixe uma terminar'),
    'in_queue': ('%s works to do. {cancel} cancels the one going on', '%s obras a fazer. {cancel} cancela a que está andando'), 'in_queue_one': ('The work is going on. {cancel} cancels it', 'A obra está andando. {cancel} cancela'),
    'try_again': ('Trying again', 'Tentando de novo'), 'next_first': ('%s. The next one goes first', '%s. A próxima passa na frente'), 'nothing_to_cancel': ('No work to cancel', 'Nenhuma obra para cancelar'),
    'cancelled': ('Cancelled at %s%%. What is left is a drawing again', 'Cancelada em %s%%. O que falta voltou a ser desenho'), 'taken_out': ('Out of the queue: it is a drawing again', 'Saiu da fila: voltou a ser desenho'),
    'same_place': ('One is drawn over the other: the order stays', 'Uma está desenhada em cima da outra: a ordem fica'), 'over_queue': ('This is drawn over works that the book still has to do', 'Isto está em cima de obras que o livro ainda vai fazer'),
    'under_queue': ('A work in the queue is drawn over it. Take that one out first', 'Uma obra da fila está em cima dela. Tire essa antes'), 'nothing_to_undo': ('Nothing to undo', 'Nada para desfazer'), 'stroke_undone': ('Stroke undone', 'Traço desfeito'),
    'nothing_to_redo': ('Nothing to redo', 'Nada para refazer'), 'stroke_redone': ('Stroke redone', 'Traço refeito'), 'redoing': ('Once more. It is paid as the first time', 'Mais uma vez. Paga-se como da primeira'),
    'other_dimension': ('That was done in another dimension', 'Isso foi feito em outra dimensão'), 'undoing': ('The land is remembering', 'A terra está lembrando'),
    'no_network': ('The book is not tied to a network in reach', 'O livro não está ligado a uma rede ao alcance'), 'ordered': ('Asked the network for %s kinds of block', 'Pedi à rede %s tipos de bloco'),
    'plume_low': ('The energy is almost over. The plume will set you down', 'A energia está no fim. A pluma vai pousar você'), 'plume_out': ('Out of energy. The plume sets you down slowly', 'Acabou a energia. A pluma desce com você devagar'),
    'plume_idle': ('Without energy in the book, the plume lifts nobody', 'Sem energia no livro, a pluma não levanta ninguém'),
    'cannot_order': ('The network has no pattern for what is missing', 'A rede não tem receita para o que falta'), 'crafting': ('The network is crafting %s', 'A rede está fabricando %s'), 'craft_failed': ('The network could not craft %s', 'A rede não conseguiu fabricar %s'),
}
for k, v in SAY.items(): w('runo.say.' + k, *v)
for k, en, pt in [('owned', '%s with an owner', '%s com dono'), ('protected', '%s protected', '%s protegidos'), ('no_item', '%s without an item', '%s sem item'), ('no_support', '%s without support', '%s sem apoio')]: w('runo.skip.' + k, en, pt)

# ---- the molds of the trail
for k, en, pt in [('street', 'Street with lamps', 'Rua com lampiões'), ('wood', 'Wooden bridge', 'Ponte de madeira'), ('stone', 'Stone bridge', 'Ponte de pedra'), ('covered', 'Covered bridge', 'Ponte coberta'), ('mine', 'Mine', 'Mina'), ('garden', 'Garden path', 'Trilha de jardim'), ('lane', 'Country lane', 'Estrada de sítio'), ('wall', 'Town wall', 'Muralha')]:
    w('runo.mold.' + k, en, pt)
for k, en, pt in [
    ('', 'Mold of the trail', 'Molde da trilha'), ('.mine', 'Choose a way', 'Escolha um caminho'), ('.open', 'Paint or change…', 'Pintar ou mudar…'), ('.now', 'Trail: %s', 'Trilha: %s'), ('.next', 'The next trail is made like this', 'A próxima trilha sai assim'), ('.name', 'Name', 'Nome'), ('.new', 'Way %s', 'Caminho %s'),
    ('.none', 'A plain path is made of the blocks you pick. To have a street, a bridge or a wall:', 'O caminho simples é feito dos blocos que você escolhe. Para ter uma rua, uma ponte ou uma muralha:'),
    ('.step.1', 'Click one on the other leaf.', 'Clique em um na outra folha.'), ('.step.2', 'Paint over it here, if you like.', 'Pinte por cima dele aqui, se quiser.'), ('.step.3', 'Use it: the trail makes it from post to post.', 'Use: a trilha o repete de poste em poste.'),
    ('.use', 'Use this one', 'Usar este'), ('.use.plain', 'Use the plain path', 'Usar o caminho simples'),
    ('.how', 'Left: paint   Right: erase   Middle: take the block', 'Esquerdo: pintar   Direito: apagar   Meio: pegar o bloco'),
    ('.all', 'All along', 'Toda ela'), ('.length', 'Its length. After this many blocks it begins again', 'O comprimento. Depois desses blocos ela recomeça'), ('.slice', 'Slice %s of %s', 'Fatia %s de %s'),
    ('.some', 'Not in every slice', 'Não em todas as fatias'), ('.turn', 'Wheel: turn it', 'Roda: girar'),
    ('.foot', 'Pillar: under a bridge, this column goes down to the ground', 'Pilar: embaixo da ponte, esta coluna desce até o chão'),
    ('.mirror', 'Both sides', 'Dois lados'), ('.no_mirror', 'One side', 'Um lado'), ('.pick', 'Choose a block', 'Escolher bloco'), ('.without', 'Plain path', 'Caminho simples'),
    ('.add', 'Begin a new one', 'Começar um novo'), ('.copy', 'Copy', 'Copiar'), ('.sure', 'Erase it?', 'Apagar mesmo?'), ('.world', 'From the world', 'Do mundo'),
    ('.world.tip', 'Copy one from the world: mark a piece of it with the Stake, stand at one of its ends looking along it, and click here', 'Copiar um do mundo: marque um pedaço dele com a Estaca, fique numa das pontas olhando ao longo dele e clique aqui'),
    ('.no_area', 'First mark a piece of road with the Stake', 'Marque antes um pedaço de estrada com a Estaca'), ('.too_large', 'Nothing there, or too large: up to %s wide, %s high and %s long', 'Nada ali, ou grande demais: até %s de largura, %s de altura e %s de comprimento'),
    ('.full', 'The book keeps up to %s. Erase one first', 'O livro guarda até %s. Apague um antes'),
]: w('runo.screen.molds' + k, en, pt)

# ---- screens
for k, en, pt in [
    ('title', 'Grimoire', 'Grimório'), ('tab.pages', 'Pages', 'Páginas'), ('tab.draft', 'Drafts', 'Rascunhos'), ('tab.diary', 'Diary', 'Diário'), ('tab.plans', 'Plans', 'Plantas'), ('tab.guide', 'Guide', 'Guia'), ('tab.language', 'Language', 'Idioma'),
    ('guide.index', 'Contents', 'Índice'), ('guide.back', 'Back', 'Voltar'), ('guide.next', 'Next: %s', 'A seguir: %s'), ('guide.norecipe', 'This world has no recipe for it', 'Este mundo não tem receita para isso'),
    ('language.note', 'Only for Runo. The rest of the game stays as it is.', 'Vale só para o Runo. O resto do jogo continua como está.'), ('language.game', 'Same as the game', 'Igual ao do jogo'),
    ('tab.settings', 'Language and sound', 'Idioma e som'), ('loud', 'Sound', 'Som'), ('loud.sounds', 'Sounds', 'Sons'), ('loud.music', 'Music', 'Música'), ('loud.off', 'off', 'mudo'),
    ('bar', 'Page bars', 'Barras de páginas'), ('creative.bar', 'Page bar %s', 'Barra de páginas %s'), ('creative', 'Creative: every rune is here, and works are free.', 'Criativo: todas as runas estão aqui, e tudo sai de graça.'),
    ('creative.own', 'What you put in this book waits here for survival.', 'O que você pôs neste livro espera aqui pela sobrevivência.'),
    ('tools', 'Tools', 'Ferramentas'), ('tools.auto', 'The book picks the right one', 'O livro escolhe a certa'), ('tools.locked', 'Always this one', 'Sempre esta'), ('tools.lock', 'Click the lock to always use this one', 'Clique no cadeado para usar sempre esta'),
    ('link.title', 'Base stock', 'Estoque da base'), ('link.need', 'Craft a Link: it is a page, like the runes', 'Fabrique um Elo: ele é uma página, como as runas'),
    ('link.none', '1. Put the Link on a page bar, like a rune', '1. Ponha o Elo numa barra de páginas, como uma runa'), ('link.how', '2. With it in hand, {use} on a chest or a network', '2. Com ele na mão, {use} num baú ou numa rede'),
    ('link.page', 'Put the Link back on a page bar', 'Ponha o Elo de volta numa barra de páginas'),
    ('link.chest', 'A chest', 'Um baú'), ('link.network', 'A network, in reach', 'Uma rede, ao alcance'), ('link.far', 'Out of reach from here', 'Fora de alcance daqui'), ('link.at', 'Tied to %s, %s, %s', 'Ligado em %s, %s, %s'), ('link.undo', 'Untie', 'Desligar'),
    ('draft.none', 'No draft around here. Open the book, pick a rune and draw', 'Nenhum rascunho por perto. Abra o livro, escolha uma runa e desenhe'), ('queue', 'To be done', 'A fazer'), ('queue.all', 'All together', 'Tudo junto'), ('queue.next', 'Waits its turn', 'Espera a vez'), ('queue.back', 'It puts the land back as it was', 'Devolve a terra como era'),
    ('queue.cancel', 'Cancel all', 'Cancelar todas'), ('queue.put', 'To the queue', 'Pôr na fila'), ('queue.up', 'Do it before', 'Fazer antes'), ('queue.down', 'Do it after', 'Fazer depois'), ('queue.out', 'Take it out: it is a drawing again', 'Tirar da fila: volta a ser desenho'), ('queue.time', 'Time', 'Tempo'), ('draft.slot', 'Draft %s', 'Rascunho %s'), ('draft.empty', 'free', 'livre'), ('draft.here', 'here', 'aqui'),
    ('draft.away', '%s blocks away', 'a %s blocos'), ('draft.elsewhere', 'in another dimension', 'em outra dimensão'), ('execute', 'Do the work', 'Executar'), ('stop', 'Stop', 'Parar'), ('order', 'Craft what is missing', 'Fabricar o que falta'), ('erase', 'Erase', 'Apagar'), ('undo', 'Undo', 'Desfazer'), ('redo', 'Redo', 'Refazer'),
    ('bill.head', 'Need', 'Precisa'), ('bill.cut', 'Cut', 'Do corte'), ('bill.bag', 'Bag', 'Mochila'), ('bill.network', 'Network', 'Rede'), ('bill.chest', 'Chest', 'Baú'), ('energy', 'Energy', 'Energia'),
    ('bill.change', 'Click: change it or leave it out', 'Clique: trocar ou deixar de fora'), ('slip', 'Click: see and change its blocks', 'Clique: ver e trocar os blocos'), ('bill.green', 'Green: there is enough of it', 'Em verde: tem o bastante'),
    ('choose.any', 'Any of these will do', 'Qualquer um serve'), ('choose.enough', '%s to spare: enough', 'Sobram %s: dá para tudo'), ('choose.some', 'You have %s of the %s it takes', 'Você tem %s dos %s que precisa'), ('choose.have', 'You have %s', 'Você tem %s'), ('choose.none_of', 'You have none', 'Você não tem'),
    ('choose', 'Change %s', 'Trocar %s'), ('choose.search', 'Search', 'Buscar'), ('choose.none', 'Nothing by that name', 'Nada com esse nome'), ('choose.back', '‹ Back', '‹ Voltar'),
    ('leave', 'Leave it out', 'Deixar de fora'), ('leave.same', 'the place stays as it is', 'o lugar fica como está'), ('leave.more', 'and %s more, unsupported', 'e mais %s, sem apoio'),
    ('leave.why', 'Not put and not asked for: the place stays as it is', 'Não é posto nem cobrado: o lugar fica como está'), ('leave.along', 'These go too, with nothing to hold them:', 'Saem junto, por ficar sem apoio:'),
    ('leave.family', 'The family stays', 'A família fica'), ('leave.only', 'This can only be left out', 'Este só dá para deixar de fora'),
    ('out', 'Left out (click: back in)', 'De fora (clique: volta)'), ('out.along', 'And %s more that went with them', 'E mais %s que saíram junto'), ('out.back', 'Click to let them in again', 'Clique para trazer de volta'),
    ('family', 'The family goes along', 'A família vai junto'), ('family.on', 'Click and they change together', 'Clique e elas trocam junto'), ('family.off', 'Click to change only %s', 'Clique para trocar só %s'), ('family.stays', '%s stays as it is', '%s fica como está'), ('family.stay', '%s others stay as they are', 'Outras %s ficam como estão'),
    ('palette', 'Blocks of the mix', 'Blocos da mistura'), ('plants', 'What to sow', 'O que semear'), ('palette.add', 'Click to choose', 'Clique para escolher'), ('palette.off', 'Click to take it out', 'Clique para tirar'), ('palette.more', 'Wheel: more or less of it', 'Roda: mais ou menos dele'),
    ('glass', 'A tool, to break faster; or up to %s hourglasses, to build faster (each one +%s%%); or a power', 'Uma ferramenta, para quebrar mais rápido; ou até %s ampulhetas, para construir mais rápido (cada uma +%s%%); ou um poder'),
    ('monolith.glass', 'A tool, to break faster; or up to %s hourglasses, to build faster (each one +%s%%)', 'Uma ferramenta, para quebrar mais rápido; ou até %s ampulhetas, para construir mais rápido (cada uma +%s%%)'),
    ('pace.cut', 'Breaking: up to the tools', 'Quebrar: quem manda é a ferramenta'), ('pace.hand', 'bare hands', 'na mão'), ('pace.place', 'Building: up to the hourglasses', 'Construir: quem manda são as ampulhetas'), ('pace.all', 'Place, paint and move', 'Colocar, pintar e mover'), ('pace.stone', 'Stone', 'Pedra'), ('pace.earth', 'Earth', 'Terra'), ('pace.wood', 'Wood', 'Madeira'), ('pace.none', 'no tool for it', 'falta ferramenta'),
    ('pace.tip', 'A better tool breaks faster, and Efficiency counts for a lot', 'Ferramenta melhor quebra mais rápido, e Eficiência conta muito'),
    ('plans.save', 'Save this plan', 'Salvar esta planta'), ('plans.none', 'No plan remembered', 'Nenhuma planta guardada'), ('plans.size', '%s × %s × %s, %s blocks', '%s × %s × %s, %s blocos'), ('plans.files', 'Schematics folder', 'Pasta schematics'), ('plans.nofiles', 'No files yet', 'Nenhum arquivo ainda'),
    ('plans.move', 'Being moved', 'De mudança'), ('plans.name', 'Name', 'Nome'), ('locked', 'Blank for now', 'Em branco por enquanto'), ('locked.hint', 'The book only writes what you already understood', 'O livro só escreve o que você já entendeu'),
    ('monolith.idle', 'Open your grimoire and touch the stone to hand over a draft', 'Abra o grimório e toque na pedra para entregar um rascunho'), ('monolith.working', 'Working: %s%%', 'Trabalhando: %s%%'), ('monolith.side', 'Drafts up to %s × %s', 'Rascunhos até %s × %s'),
    ('monolith.tools', 'Empty: uses the tools of the grimoire', 'Vazio: usa as ferramentas do grimório'), ('monolith.heart', 'Heart of the Mountain', 'Coração da Montanha'), ('monolith.queue', 'Waiting: %s', 'Na fila: %s'),
    ('monolith.supply.0', 'No network. Put a block of one against the stone, or touch the stone with the Link', 'Sem rede. Encoste um bloco dela na pedra, ou toque na pedra com o Elo'), ('monolith.supply.1', 'Tied to a chest', 'Ligado a um baú'), ('monolith.supply.2', 'Tied to a network', 'Ligado a uma rede'),
    ('monolith.supply.3', 'Tied, but out of reach. A wireless access point has to reach the stone', 'Ligado, mas fora de alcance. Um ponto de acesso sem fio precisa alcançar a pedra'), ('monolith.supply.4', 'A network touches the stone', 'Uma rede encosta na pedra'),
]: w('runo.screen.' + k, en, pt)
for k, en, pt in [('working', 'Working', 'Trabalhando'), ('no_material', 'Waiting for blocks', 'Esperando blocos'), ('no_energy', 'Waiting for energy', 'Esperando energia'), ('no_room', 'No room for what is cut', 'Sem espaço para o que sai'), ('no_tool', 'No tool for this block', 'Sem ferramenta para esse bloco'), ('away', 'The place is not loaded', 'O lugar não está carregado')]: w('runo.status.' + k, en, pt)

# ---- the mouse, by name, wherever the game would say "Button 1"
for k, en, pt in [('left', 'left button', 'botão esquerdo'), ('right', 'right button', 'botão direito'), ('middle', 'middle button', 'botão do meio'), ('wheel', 'wheel', 'roda')]: w('runo.button.' + k, en, pt)

# ---- the diary: quote, story, and how things work
CH = [
    ('hum', 'The Hum', 'O zumbido', 'root',
     'I put my ear to the amethyst and it answered. Ilara laughed. She said it was not the amethyst, it was what lives inside it.', 'Encostei o ouvido na ametista e ela respondeu. Ilara riu. Disse que não era a ametista, era o que mora dentro dela.',
     ['Long before you, a people lived here who did not build on top of the land. They came to terms with it. They were the Runo.', 'They found that the ground has memory. Every hill remembers the shape it had, and can be talked into another. What lets you hear it is telurite, a golden crystal hidden in amethyst.', 'Each Runo had a book. It woke up blank, and only wrote what its owner had already understood.'],
     ['Muito antes de você, viveu aqui um povo que não construía em cima da terra. Eles combinavam com ela. Eram os Runo.', 'Eles descobriram que o chão tem memória. Todo morro lembra a forma que já teve e pode ser convencido a ter outra. Quem deixa escutar é a telurita, um cristal dourado escondido na ametista.', 'Cada Runo tinha um livro. Ele acordava em branco e só escrevia o que o dono já tinha entendido.'],
     ['Full amethyst clusters hide a shard, once in eight.', 'Hit the air with the book in your hand and it floats beside you, open. Hold it in the other hand and it opens there.', 'While it is open, 1 to 9 and the wheel turn its pages instead of your hotbar.', 'It is a battery: any charger fills it, and so do shards.'],
     ['Um agregado de ametista crescido esconde uma lasca, uma vez em oito.', 'Bata no ar com o livro na mão e ele flutua aberto ao seu lado. Na outra mão, ele abre ali mesmo.', 'Enquanto está aberto, 1 a 9 e a roda do mouse viram as páginas em vez da sua barra.', 'Ele é uma bateria: qualquer carregador enche, e lascas também.'], ['telurite_shard', 'grimoire']),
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
     ['Raise a mountain of %s blocks in a single draft of the Rune of the Mountain, paying for every one.', 'The Heart of the Mountain makes a Monolith four times wider and three times faster.', 'The land that listens also knows how to let go. The Telurite Plume lifts whoever has the book open.'],
     ['Erga uma montanha de %s blocos num só rascunho da Runa da Montanha, pagando cada um.', 'O Coração da Montanha deixa o Monólito quatro vezes mais largo e três vezes mais rápido.', 'A terra que escuta também sabe soltar. A Pluma de Telurita levanta quem está com o livro aberto.'], ['rune_river', 'rune_mountain', 'rune_tide', 'heart_of_the_mountain', 'telurite_plume']),
]
for key, en, pt, adv, qe, qp, se, sp, he, hp, items in CH:
    b = f'runo.diary.{key}'
    w(b, en, pt)
    w(b + '.quote', qe, qp)
    for n, (x, y) in enumerate(zip(se, sp)): w(f'{b}.story.{n}', x, y)
    for n, (x, y) in enumerate(zip(he, hp)): w(f'{b}.how.{n}', x, y)

for k, en, pt, de, dp in [
    ('apprentice', 'The First Page', 'A primeira página', "Make an Apprentice's Grimoire from a book and an amethyst shard", 'Faça um Grimório do Aprendiz com um livro e um fragmento de ametista'),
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
    ('plume', 'The Land Lets Go', 'A terra solta', 'Make a Telurite Plume', 'Faça uma Pluma de Telurita'),
    ('debt_settled', 'Debt Settled', 'Dívida quitada', "Raise Ilara's mountain, paying for every block", 'Erga a montanha de Ilara pagando cada bloco'),
]:
    w(f'advancement.runo.{k}', en, pt)
    w(f'advancement.runo.{k}.desc', de, dp)

for k, en, pt in [
    ('grimoire.open', 'Grimoire opens', 'Grimório abre'), ('grimoire.close', 'Grimoire closes', 'Grimório fecha'), ('grimoire.float', 'Grimoire floats', 'Grimório flutua'), ('grimoire.page', 'Page turns', 'Página vira'), ('grimoire.awaken', 'Grimoire awakens', 'Grimório acorda'),
    ('grimoire.draw', 'Rune draws', 'Runa desenha'), ('grimoire.stake', 'Stake sets', 'Estaca finca'), ('grimoire.copy', 'Ground remembers', 'Chão lembra'), ('grimoire.link', 'Link closes', 'Elo fecha'), ('grimoire.charge', 'Grimoire charges', 'Grimório carrega'),
    ('grimoire.rise', 'Plume lifts', 'Pluma levanta'), ('grimoire.alight', 'Plume settles', 'Pluma pousa'), ('work.start', 'Land listens', 'Terra escuta'), ('work.finish', 'Work ends', 'Obra termina'), ('work.fail', 'Land refuses', 'Terra recusa'), ('work.cut', 'Earth loosens', 'Terra se solta'), ('work.land', 'Earth settles', 'Terra assenta'), ('work.lift', 'Building rises', 'Construção sobe'),
    ('work.let_down', 'Building lands', 'Construção pousa'), ('monolith.hum', 'Monolith hums', 'Monólito zumbe'), ('geode.hum', 'Geode hums', 'Geodo zumbe'), ('story.debt_settled', 'A debt is settled', 'Uma dívida é quitada'),
]: w('subtitles.runo.' + k, en, pt)

# ---- the guide: how to do each thing, for whoever has just started. {names} are keys and settings, filled in by the game.
# t: text, s: a numbered step, h: a small title, l: text with lines under it that lead to other chapters, r: the recipe of an item, i: items side by side, k: the table of keys, o: a hill that is cut through
def t(en, pt): return 't', en, pt
def s(en, pt): return 's', en, pt
def h(en, pt): return 'h', en, pt
def l(en, pt, *to): return 'l', en, pt, list(to)
def r(item): return 'r', item
def i(*items): return 'i', list(items)
def c(en, pt): return 'c', en, pt  # only in creative, before all the rest: it comes last here, for the others to keep their numbers


# The contents: all of it is on the first two leaves, so that nothing has to be looked for, and this is also the order of the chapters.
GROUPS = [
    ('first', 'First steps', 'Primeiros passos', 'start shard book rune energy draw work'),  # to be done in this order
    ('book', 'The book and the work', 'O livro e a obra', 'tools fly far faster stock covers measure blocks queue'),
    ('runes', 'Runes', 'Runas', 'level path line molds pull sculpt shape loft paint gradient mountain copy'),
    ('work', 'Base and help', 'Base e ajuda', 'monolith farm keys trouble'),
]
GUIDE = [
    # (id, icon, advancement that ticks it off, English, Portuguese, what is on it)
    ('start', 'apprentice_grimoire', 'apprentice', 'Start here', 'Comece aqui', [
        t('Runo lets you change the land by drawing. You point, you draw, you see how it will look, and only then tell the book to do it.',
          'O Runo deixa você mudar a terra desenhando. Você aponta, desenha, vê como vai ficar e só então manda fazer.'),
        t('The blocks come out of your stock, your tools wear down and your energy pays. Nothing comes from nowhere.',
          'Os blocos saem do seu estoque, as suas ferramentas se gastam e a sua energia paga. Nada surge do nada.'),
        r('apprentice_grimoire'),
        t('This first book only teaches. The next one, the grimoire, moves the land, and the guide goes on inside it.',
          'Este primeiro livro só ensina. O próximo, o grimório, é o que mexe na terra, e o guia continua dentro dele.'),
        t('Follow the first list of the contents from top to bottom. Each step you finish gets a mark.',
          'Siga a primeira lista do índice, de cima para baixo. Cada passo que você termina ganha uma marca.'),
        c('You are in creative: the grimoire already has every rune, and no work asks for anything. Take one, draw, and press {execute}.',
          'Você está no criativo: o grimório já tem todas as runas, e a obra não pede nada. Pegue um, desenhe e aperte {execute}.')]),
    ('shard', 'telurite_shard', 'root', 'Find telurite', 'Achar telurita', [
        t('Telurite has no ore of its own. It hides inside amethyst.', 'A telurita não tem um minério só dela. Ela se esconde na ametista.'),
        i('minecraft:amethyst_cluster', 'telurite_shard'),
        s('Look for an amethyst geode: a ball of smooth dark stone, white inside, and purple in the middle. It is underground, below height 30.',
          'Procure um geodo de ametista: uma bola de pedra escura e lisa, branca por dentro e roxa no meio. Ele fica no subsolo, abaixo da altura 30.'),
        s('Inside it, break the amethyst clusters: the crystals that are fully grown, with specks of gold. The small buds do not count.',
          'Dentro dele, quebre os agregados de ametista: os cristais que já cresceram por completo, com pingos de ouro. Os pequenos não contam.'),
        s('About 1 in {chance} drops a telurite shard, and more do with Fortune. Do not use Silk Touch, it takes the crystal whole.',
          'Mais ou menos 1 em cada {chance} solta uma lasca de telurita, e mais com Fortuna. Não use Toque Suave, ele leva o cristal inteiro.'),
        t('The crystals grow back on the budding amethyst. Leave those blocks where they are and come back later.',
          'Os cristais crescem de novo nas drusas de ametista. Deixe esses blocos no lugar e volte mais tarde.')]),
    ('book', 'grimoire', 'book_awake', 'Wake the grimoire', 'Acordar o grimório', [
        t('The first shard you pick up wakes the Apprentice\'s Grimoire you carry: it becomes a grimoire, and it is yours.',
          'A primeira lasca que você pega acorda o Grimório do Aprendiz que estiver com você: ele vira um grimório, e é seu.'),
        t('Need another one later? You can also make it:', 'Precisa de outro depois? Também dá para fazer:'),
        r('grimoire'),
        h('To open it', 'Para abrir'),
        s('With the book in your hand, press the {hit} looking at the air. It floats beside you, open.', 'Com o livro na mão, aperte o {hit} olhando para o ar. Ele flutua ao seu lado, aberto.'),
        s('Or press {book} with the book in your inventory.', 'Ou aperte {book} com o livro no inventário.'),
        s('Or hold it in your other hand ({swap}). It opens right there.', 'Ou segure na outra mão ({swap}). Ele abre ali mesmo.'),
        t('{book} again closes it. {sneak} + {book} puts it away.', '{book} de novo fecha. {sneak} + {book} guarda.'),
        t('With the book open, {pages} opens this screen, and closes it too.', 'Com o livro aberto, {pages} abre esta tela, e fecha também.'),
        t('Lost it? Make another. What was written comes back with it; only the energy is gone.', 'Perdeu? Faça outro. O que estava escrito volta junto; só a energia se perde.')]),
    ('rune', 'rune_plain', 'first_rune', 'Put runes in the book', 'Pôr runas no livro', [
        t('Each rune is a tool, and it works from inside the book. The Rune of the Plain is the best one to begin with.', 'Cada runa é uma ferramenta, e funciona de dentro do livro. A Runa da Planície é a melhor para começar.'),
        r('rune_plain'),
        s('With the book open, press {pages} and go to the Pages bookmark.', 'Com o livro aberto, aperte {pages} e vá ao marcador Páginas.'),
        s('Put the rune on the page bar.', 'Ponha a runa na barra de páginas.'),
        s('Put a pickaxe, a shovel and an axe in Tools. They are what breaks the blocks, and the better they are, the faster it goes.', 'Ponha uma picareta, uma pá e um machado em Ferramentas. São eles que quebram os blocos, e quanto melhores, mais rápido.'),
        s('Close the screen. With the book open, 1 to 9 and the wheel choose the page.', 'Feche a tela. Com o livro aberto, 1 a 9 e a roda do mouse escolhem a página.'),
        t('The rune you choose turns into a tool in your hand. Close the book and your hotbar is back.', 'A runa escolhida vira uma ferramenta na sua mão. Feche o livro e a sua barra de itens volta.'),
        t('There are two page bars, so every page fits. {bar} goes to the other one, and so does {sprint} + wheel.', 'São duas barras de páginas, e cabe tudo. {bar} passa para a outra, e {sprint} + roda também.'),
        t('To put a block by hand, aim at one like it and press the {pick}: it goes to your hand, from the bag or from the base. The page brings the rune back.', 'Para colocar um bloco à mão, mire num igual e aperte o {pick}: ele vai para a sua mão, da mochila ou da base. A página traz a runa de volta.'),
        l('Tools has room for more than tools. Each of these has a chapter of its own:', 'Em Ferramentas cabe mais que ferramenta. Cada coisa tem o seu capítulo:', 'tools', 'fly', 'far', 'faster'),
        c('You are in creative: every rune is already here, lent. Click one on the Pages leaf and draw. What you put in the book yourself waits for survival.',
          'Você está no criativo: todas as runas já estão aqui, emprestadas. Clique numa na folha Páginas e desenhe. O que você mesmo pôs no livro espera pela sobrevivência.')]),
    ('energy', 'telurite_shard', None, 'Give it energy', 'Dar energia', [
        t('Every block that is moved costs energy:', 'Cada bloco mexido custa energia:'),
        t('cutting: {cut} FE\nplacing: {place} FE\npainting: {paint} FE\nmoving: {move} FE', 'cortar: {cut} FE\ncolocar: {place} FE\npintar: {paint} FE\nmudar de lugar: {move} FE'),
        s('Hold a telurite shard and press the {use}: {shard} FE go into the book.', 'Segure uma lasca de telurita e aperte o {use}: {shard} FE vão para o livro.'),
        s('Or put the book in any item charger of another mod. It charges like a battery.', 'Ou ponha o livro em qualquer carregador de itens de outro mod. Ele carrega como uma bateria.'),
        t('The golden bar on the Pages leaf shows how much there is. Drawing costs nothing.', 'A barra dourada na folha Páginas mostra quanto tem. Desenhar não custa nada.'),
        c('You are in creative: no work asks for energy, nor for blocks and tools.', 'Você está no criativo: a obra não pede energia, nem blocos, nem ferramentas.')]),
    ('draw', 'stake', 'first_draft', 'Draw', 'Desenhar', [
        t('Let us level a piece of ground. Nothing changes in the world yet.', 'Vamos nivelar um pedaço de chão. Nada muda no mundo ainda.'),
        s('Open the book ({book}) and choose the Rune of the Plain.', 'Abra o livro ({book}) e escolha a Runa da Planície.'),
        s('Aim at a block that is at the height you want.', 'Mire num bloco que esteja na altura que você quer.'),
        s('Hold the {use} and sweep over the land. Everything goes to the height of that first block.', 'Segure o {use} e passe a mira pelo terreno. Tudo vai para a altura daquele primeiro bloco.'),
        s('Look at the drawing: red goes away, blue comes in.', 'Olhe o desenho: vermelho sai, azul entra.'),
        s('{sneak} + wheel changes the size of the brush.', '{sneak} + roda muda o tamanho do pincel.'),
        s('Too much? Hold the {hit} over the drawing, and the same brush takes it back. Off the drawing, that button mines as always.', 'Passou do ponto? Segure o {hit} em cima do desenho e o mesmo pincel subtrai. Fora do desenho, esse botão minera como sempre.'),
        t('Made a mistake? {undo} takes back the last stroke, {redo} brings it again and {clear} erases the whole draft. All of it is free.', 'Errou? {undo} desfaz o último traço, {redo} refaz e {clear} apaga o rascunho inteiro. Tudo de graça.')]),
    ('work', 'minecraft:iron_shovel', 'first_work', 'Do the work', 'Executar a obra', [
        s('Read the bill in the corner of the screen: how much is cut, how much is placed, the energy, and what is missing.', 'Leia a conta no canto da tela: quanto sai, quanto entra, a energia e o que falta.'),
        s('Get what is missing and keep it in your inventory, or press {blocks} and use another block in its place.', 'Junte o que falta e deixe no inventário, ou aperte {blocks} e use outro bloco no lugar.'),
        s('Press {execute}. The book works by itself, block by block.', 'Aperte {execute}. O livro trabalha sozinho, bloco por bloco.'),
        t('What is cut goes to your inventory, and is used to fill where it is needed.', 'O que é cortado vai para o seu inventário e já é usado para preencher onde falta.'),
        t('Stay around. If you go too far, the work waits, and goes on when you come back.', 'Fique por perto. Se você for longe demais, a obra espera e continua quando você voltar.'),
        t('Did not like it? {undo} puts the land back as it was. The blocks come back, the energy does not. {redo} does it again, and is paid again.', 'Não gostou? {undo} devolve a terra como era. Os blocos voltam, a energia não. {redo} faz de novo, e paga de novo.'),
        t('If a block runs out, the work waits, and the corner of the screen says which. Bring more, or press {blocks} and choose another: it goes on by itself, as the same work.', 'Se um bloco acabar, a obra espera, e o canto da tela diz qual. Traga mais, ou aperte {blocks} e escolha outro: ela continua sozinha, como a mesma obra.'),
        l('Something else to do? Draw it while this one goes on, and press {execute}: it waits its turn. {cancel} cancels the one going on.', 'Tem mais coisa para fazer? Desenhe enquanto esta anda e aperte {execute}: ela espera a vez. {cancel} cancela a que está andando.', 'queue', 'blocks')]),
    # ---- from here on, to look up
    ('keys', 'minecraft:lever', None, 'Keys', 'Teclas', [
        ('k', [('use', 'draw with the tool', 'desenhar com a ferramenta'), ('hit', 'take back, choose or copy', 'subtrair, escolher ou copiar'), ('sneakwheel', 'size of the brush', 'tamanho do pincel'), ('numbers', 'choose the page', 'escolher a página'), ('bar', 'the other page bar', 'a outra barra de páginas'),
               ('book', 'open or close the book', 'abrir ou fechar o livro'), ('pages', 'this screen', 'esta tela'), ('blocks', 'blocks of the drawing', 'blocos do desenho'), ('pick', 'block to put by hand', 'bloco para colocar à mão'), ('tools', 'break with a tool of the book', 'quebrar com uma ferramenta do livro'), ('sneakbook', 'put the book away', 'guardar o livro'), ('execute', 'do the work, or put it in the queue', 'executar a obra, ou pôr na fila'), ('cancel', 'cancel the work going on', 'cancelar a obra que está andando'),
               ('undo', 'undo', 'desfazer'), ('redo', 'redo', 'refazer'), ('clear', 'erase the draft', 'apagar o rascunho'), ('mode', 'mode of the rune; hold it to see all', 'modo da runa; segure para ver todos')]),
        t('You can change them in Options, Controls, Runo.', 'Dá para trocar em Opções, Controles, Runo.'),
        t('Try it: press one, and its line lights up.', 'Experimente: aperte uma delas e a linha acende.')]),
    ('measure', 'plumb', None, 'Measure and mark', 'Medir e marcar', [
        r('plumb'),
        t('The Plumb lights up the shape of the land and shows the height of where you aim. The {use} marks where to measure from: then it tells how much higher, how far and how steep it is to where you aim. Click the mark again and it is gone.', 'O Prumo acende a forma do terreno e mostra a altura de onde você mira. O {use} marca de onde medir: aí ele diz quanto sobe, a que distância fica e com que inclinação. Clique de novo na marca e ela some.'),
        t('{mode} turns it into a mirror. Click the {use} on the ground and it stands there, along the way you look. From then on every rune draws on both sides, or in all four corners if you set two of them.', '{mode} faz dele um espelho. Clique o {use} no chão e ele fica ali, na direção em que você olha. Daí em diante toda runa desenha dos dois lados, ou nos quatro cantos se você puser dois.'),
        t('The other side keeps its own land and pays its own bill. Click the mirror again, or the {hit}, and it is gone.', 'O outro lado continua com o terreno dele e paga a própria conta. Clique de novo no espelho, ou o {hit}, e ele some.'),
        r('stake'),
        t('The Stake marks an area. Hold the {use} on one corner and let go on the other.', 'A Estaca marca uma área. Segure o {use} num canto e solte no outro.'),
        t('Or just click on a building, or on a tree: the mark goes around all of it. The land it stands on stays out. Click again for that block alone.', 'Ou só clique numa construção, ou numa árvore: a marca abraça ela inteira. O chão embaixo fica de fora. Clique de novo para marcar só aquele bloco.'),
        t('Hold the {hit} on a face and drag to adjust it. {sneak} + {hit} takes the mark away.', 'Segure o {hit} numa face e arraste para ajustar. {sneak} + {hit} tira a marca.'),
        t('Start to draw inside the marked area, and the rune works on all of it at once.', 'Comece a desenhar dentro da área marcada e a runa trabalha nela inteira de uma vez.')]),
    ('level', 'rune_wind', None, 'Level and smooth', 'Nivelar e suavizar', [
        r('rune_plain'),
        t('Rune of the Plain: hold the {use} and sweep. Everything goes to the height of the first block.', 'Runa da Planície: segure o {use} e passe a mira. Tudo vai para a altura do primeiro bloco.'),
        t('{mode} turns it to terraces, as rice is grown on: the hill goes in steps of 2, 3, 4 or 6 blocks, counted from the first one you touch. The Moss by slope then lays stone on their walls.', '{mode} passa para terraços, como os de plantar arroz: o morro fica em degraus de 2, 3, 4 ou 6 blocos, contados do primeiro que você toca. O Musgo por inclinação depois põe pedra nas paredes.'),
        t('Two more ways hold it to one side: only cut takes the bumps off and leaves the hollows, only fill does the opposite.', 'Outros dois modos só mexem de um lado: só cortar tira os calombos e deixa os buracos, só encher faz o contrário.'),
        l('To fill a valley and leave it hollow inside:', 'Para encher um vale e deixar oco por dentro:', 'mountain'),
        r('rune_wind'),
        t('Rune of the Wind: hold the {use} over steps and edges. The longer you hold, the smoother it gets.', 'Runa do Vento: segure o {use} sobre degraus e quinas. Quanto mais tempo, mais liso fica.'),
        t('{mode} makes it stronger, {sneak} + {mode} softer. At full strength a small hill comes out nearly flat.', '{mode} deixa mais forte, {sneak} + {mode} mais fraco. Na força máxima, um morro pequeno fica quase plano.')]),
    ('path', 'rune_slope', None, 'Ways and water', 'Caminhos e águas', [
        r('rune_slope'),
        t('Rune of the Slope: hold the {use} where the ramp begins and let go where it ends. It joins the two heights.', 'Runa da Ladeira: segure o {use} onde a rampa começa e solte onde ela termina. Ela liga as duas alturas.'),
        t('{mode} makes it in half steps: slabs, and stairs where it is steep, so you walk up without a jump. The {hit} picks the blocks, as long as there is a slab of them.', '{mode} faz ela em meio degrau: lajes, e escadas onde é íngreme, para subir andando, sem pular. O {hit} escolhe os blocos, desde que exista laje deles.'),
        r('rune_trail'),
        t('Rune of the Trail: each click of the {use} sets a post, and the trail bends through all of them. Click the last one again and it is drawn.', 'Runa da Trilha: cada clique do {use} finca um poste, e a trilha faz curva por todos. Clique de novo no último e ela fica desenhada.'),
        t('Held down, the {use} draws it by hand, following where you look. The {hit} takes the last post back.', 'Segurado, o {use} desenha à mão, seguindo o seu olhar. O {hit} tira o último poste.'),
        t('It is level from side to side and never too steep to walk. It is worn earth, or the blocks you choose with the {hit} before the first post. Where the water is too deep to stand in, it goes over it on piers by itself.', 'Ela é plana de um lado ao outro e nunca íngreme demais para andar. É de terra batida, ou dos blocos que você escolher com o {hit} antes do primeiro poste. Onde a água não dá pé, ela vira ponte sozinha, com pilares.'),
        t('{mode} turns it into a bridge or a tunnel, from the first post to the last. A straight bridge stands on piers; the wheel makes it an arch, or lets it hang. A tunnel walls off the water it meets.', '{mode} faz dela uma ponte ou um túnel, do primeiro poste ao último. A ponte reta fica sobre pilares; a roda faz dela um arco, ou a deixa pender. O túnel fecha a água que encontrar.'),
        t('The last two ways of {mode} are the path and the bridge in half steps. Slabs and stairs you pick always go where they fit: stairs only where it climbs.', 'Os dois últimos modos do {mode} são o caminho e a ponte em meio degrau. Laje e escada que você escolher vão sempre onde cabem: escada, só onde sobe.'),
        l('A road of your own, with kerbs, rails and lamps, is made with a mold:', 'Uma estrada do seu jeito, com guia, grade e lampião, se faz com um molde:', 'molds'),
        r('rune_river'),
        t('Rune of the River: hold the {use} where the river begins and let go where it ends. Before letting go, the wheel changes the depth.', 'Runa do Rio: segure o {use} onde o rio começa e solte onde ele termina. Antes de soltar, a roda muda a profundidade.'),
        t('It wanders as rivers do. To choose the way yourself, press the {hit} while you hold: it bends there and goes on to where you aim.', 'Ele faz curvas sozinho, como rio de verdade. Para escolher o caminho, aperte o {hit} enquanto segura: ele dobra ali e segue até onde você mira.'),
        l('It also goes from point to point, one click for each, like the Trail. And every point can still be moved:', 'Ele também vai de ponto em ponto, um clique em cada, como a Trilha. E todo ponto ainda pode mudar de lugar:', 'line'),
        t('{mode} chooses between water and a dry bed.', '{mode} escolhe entre água e leito seco.'),
        r('rune_tide'),
        t('Rune of the Tide: aim at a lake and all of it lights up. Hold the {use} and pull: its whole face goes up or down with you. Or click on the bank, and the water comes up to that block; a dry hollow is filled the same way. One bucket of water in the bag is enough.', 'Runa da Maré: mire num lago e ele acende inteiro. Segure o {use} e puxe: a água toda sobe ou desce com você. Ou clique na margem, e a água vem até aquele bloco; um buraco seco se enche do mesmo jeito. Basta um balde de água na bolsa.'),
        t('It stops at the lowest place of the rim, where a golden light shows; {mode} builds a wall there instead. A lake that runs into the sea is closed with a fence: at the narrows, or in a round piece, whose size is {sneak} and the wheel. To choose the place yourself, hold the {hit} and draw a line from shore to shore.', 'Ela para no ponto mais baixo da borda, onde acende uma luz dourada; {mode} ergue ali uma barragem. Um lago que dá no mar é fechado com uma cerca: no estreito, ou num pedaço redondo, que muda de tamanho com {sneak} e a roda. Para escolher o lugar, segure o {hit} e trace uma linha de margem a margem.')]),
    ('line', 'minecraft:lead', None, 'Lines with points', 'Linhas com pontos', [
        t('A trail, a river, and the lines and walls of the Compass go from point to point. Until you press {execute}, every point can be changed, even after the line is drawn.', 'Uma trilha, um rio, e as linhas e paredes do Compasso vão de ponto em ponto. Até você apertar {execute}, qualquer ponto pode mudar, mesmo com a linha já desenhada.'),
        s('Aim at a point: it lights up. Hold the {use} and drag it to another place.', 'Mire num ponto: ele acende. Segure o {use} e arraste para outro lugar.'),
        s('Turn the wheel over it, and it goes up or down. The line passes through the air, and a trail takes its land along. In a river, the wheel is how deep it goes.', 'Gire a roda em cima dele, e ele sobe ou desce. A linha passa pelo ar, e a trilha leva a terra junto. No rio, a roda é a profundidade.'),
        s('While it is in your hand, a click on the line itself, between two points, puts one more there. The {hit} takes away the one that is lit.', 'Com ela na mão, um clique na própria linha, entre dois pontos, põe mais um ali. O {hit} tira o que estiver aceso.'),
        s('Click the last point again to end the line. Click the first one, and it closes in a loop: a moat, or a wall around the house. To take a line that is drawn into your hand again, click on any of its points.', 'Clique de novo no último ponto para terminar a linha. Clique no primeiro, e ela se fecha em volta: um fosso, ou um muro em torno da casa. Para pegar de novo na mão uma linha já desenhada, clique em qualquer ponto dela.'),
        t('A ruler goes along the line, with a knot at every five blocks and a number at every ten. Under the aim are its length and the height of the point.', 'Uma régua acompanha a linha, com um nó a cada cinco blocos e um número a cada dez. Embaixo da mira ficam o comprimento dela e a altura do ponto.'),
        t('Hold {mode} over a line: at the end of the list it changes to corners or curves, to pieces with gaps between them, and to open or closed.', 'Segure {mode} em cima de uma linha: no fim da lista, ela passa para cantos ou curvas, para pedaços com vão entre eles, e para aberta ou fechada.'),
        t('{undo} takes back one step at a time. {clear} lets go of the line that is in your hand.', '{undo} volta um passo de cada vez. {clear} solta a linha que está na sua mão.'),
        l('And the blocks can change along the way:', 'E os blocos podem mudar pelo caminho:', 'gradient')]),
    ('pull', 'rune_sprout', None, 'Raise and dig', 'Erguer e cavar', [
        r('rune_sprout'),
        t('Rune of the Sprout: aim at a face, hold the {use} and look up or aside to pull it out. The wheel adjusts block by block.', 'Runa do Broto: mire numa face, segure o {use} e mova o olhar para puxar para fora. A roda acerta bloco por bloco.'),
        r('rune_well'),
        t('Rune of the Well: the same, inwards. Good for cellars, wells and tunnels.', 'Runa do Poço: igual, para dentro. Boa para porões, poços e túneis.'),
        t('{mode} chooses between the brush and the whole face: then all that is flush with the block you grab moves together, a wall or a terrace. What would move is lit.', '{mode} escolhe entre o pincel e a face inteira: aí tudo que está no mesmo plano do bloco que você pegar anda junto, uma parede ou um patamar. O que vai andar fica aceso.'),
        t('A click without pulling does the last measure again: raise one wall by five, then just click on the others. The Rune of the Mountain does it too.', 'Um clique sem puxar repete a última medida: erga uma parede em cinco e depois só clique nas outras. A Runa da Montanha também faz isso.'),
        l('To raise something hollow inside, and save blocks:', 'Para erguer algo oco por dentro, e poupar blocos:', 'mountain')]),
    ('sculpt', 'rune_pebble', None, 'Sculpt', 'Lapidar', [
        r('rune_pebble'),
        t('Rune of the Pebble: hold the {use} over corners and edges, and they get round.', 'Runa do Seixo: segure o {use} em cantos e quinas, e eles ficam arredondados.'),
        t('{mode} changes what it does: polish, carve a layer off, add one, or roughen.', '{mode} muda o que ela faz: polir, tirar uma camada, pôr uma ou lascar.'),
        t('To roughen is the opposite of to polish: smooth stone gets bites and bumps, like a real cliff. Hold as long as you like, it goes no deeper. Press again to go on.', 'Lascar é o contrário de polir: a pedra lisa ganha mordidas e saliências, como um paredão de verdade. Pode segurar, que não afunda. Aperte de novo para ir além.'),
        t('It works on walls and ceilings too, and over what is only drawn. At size 1, it is one block at a time.', 'Vale em paredes e tetos também, e por cima do que está só desenhado. No tamanho 1, é um bloco por vez.')]),
    ('shape', 'rune_compass', None, 'Build shapes', 'Erguer formas', [
        r('rune_compass'),
        t('Rune of the Compass: hold the {use} where the shape begins, or at its centre, and drag. It is as wide as you open it.', 'Runa do Compasso: segure o {use} onde a forma começa, ou no centro dela, e arraste. Ela fica da largura que você abrir.'),
        t('{mode} changes the shape; held, it shows all ten: line, wall, floor, box, disc, tower, dome, sphere, cone and surface.', '{mode} muda a forma; segurada, mostra as dez: linha, parede, piso, caixa, disco, torre, cúpula, esfera, cone e superfície.'),
        t('While you drag, the wheel changes the height. A line bends with it: up is an arch, down is a hanging rope.', 'Enquanto arrasta, a roda muda a altura. A linha se curva com ela: para cima vira arco, para baixo vira corda pendurada.'),
        t('{sneak} + wheel makes it full, or hollow with walls as thick as you like.', '{sneak} + roda deixa a forma cheia, ou oca com a parede da grossura que você quiser.'),
        l('A line or a wall can also go from point to point, one click for each:', 'A linha e a parede também vão de ponto em ponto, um clique em cada:', 'line'),
        l('A surface is stretched between two lines:', 'A superfície se estica entre duas linhas:', 'loft'),
        t('It is made of the block you began on. To choose others, press the {hit} on them: the mix is the same one of the Moss.', 'Ela é feita do bloco em que você começou. Para escolher outros, aperte o {hit} neles: a mistura é a mesma do Musgo.')]),
    ('loft', 'minecraft:oak_stairs', None, 'Surfaces', 'Superfícies', [
        t('A roof between the eave and the ridge, a hull, a sail, a tent, a slope: mark two lines, and Runo stretches blocks from one to the other, without a hole.', 'Um telhado entre o beiral e a cumeeira, um casco, uma vela, uma tenda, uma encosta: marque duas linhas, e o Runo estica blocos de uma até a outra, sem buraco.'),
        s('With the Rune of the Compass, hold {mode} and pick surface. Mark the first line, one click for each point, and click on its last one again.', 'Com a Runa do Compasso, segure {mode} e escolha superfície. Marque a primeira linha, um clique em cada ponto, e clique de novo no último.'),
        s('Now the other line, the same way. What will be there is seen all along, and it follows the aim. A click on its last point, and it is drawn.', 'Agora a outra linha, do mesmo jeito. O que vai ficar aparece o tempo todo, e acompanha a mira. Um clique no último ponto dela, e está desenhado.'),
        t('With the {use} held, one stroke is a whole line, from one end to the other: two strokes make a roof.', 'Com o {use} segurado, um traço é uma linha inteira, de uma ponta à outra: dois traços fazem um telhado.'),
        t('When the second line is a single point, it all runs to a tip. A click on the first point of a line closes both all around: a tent, a funnel, a tower that gets narrower.', 'Quando a segunda linha é um ponto só, tudo termina em ponta. Um clique no primeiro ponto de uma linha fecha as duas em volta: uma tenda, um funil, uma torre que afina.'),
        s('Away from the points, the wheel makes it swell or sink. Over a point, it is the height of that point. {sneak} + wheel is how thick it is.', 'Fora dos pontos, a roda a faz estufar ou afundar. Em cima de um ponto, é a altura dele. {sneak} + roda é a grossura.'),
        t('At the end of the list of {mode} are corners instead of curves, and the gradient, from the first line to the second.', 'No fim da lista de {mode} estão os cantos em vez de curvas, e o gradiente, da primeira linha até a segunda.'),
        l('Like those of any line, its points can be moved, raised and taken away until {execute}:', 'Como os de qualquer linha, os pontos dela podem mudar de lugar, subir e sair até o {execute}:', 'line')]),
    ('paint', 'rune_moss', None, 'Paint and sow', 'Pintar e semear', [
        r('rune_moss'),
        s('With the Rune of the Moss, press the {hit} on each block you want in the mix.', 'Com a Runa do Musgo, aperte o {hit} em cada bloco que você quer na mistura.'),
        s('Hold the {use} and sweep over the ground. Only the surface changes; the shape stays.', 'Segure o {use} e passe a mira no chão. Só a superfície muda; a forma fica.'),
        s('{sneak} + {hit} forgets the mix.', '{sneak} + {hit} esquece a mistura.'),
        t('{sneak} + {mode} opens a list of every block, to choose from there.', '{sneak} + {mode} abre uma lista com todos os blocos, para escolher por ela.'),
        t('In that list, or in Drafts, turn the wheel over a block of the mix to have more or less of it: three parts of stone to one of moss, say.', 'Nessa lista, ou em Rascunhos, gire a roda em cima de um bloco da mistura para ter mais ou menos dele: três partes de pedra para uma de musgo, por exemplo.'),
        t('{mode} changes how the mix lies. By height, the first block you picked is at the foot of the land and the last at its top. By slope, the first is for the flat and the last for the cliffs.', '{mode} muda como a mistura se espalha. Por altura, o primeiro bloco escolhido fica no pé do terreno e o último no topo. Por inclinação, o primeiro fica no plano e o último nos paredões.'),
        t('And in place of one kind only: what you touch first is painted, and everything else stays.', 'E só no lugar de um tipo: o que você tocar primeiro é pintado, e todo o resto fica.'),
        t('The brush keeps to what the stroke began on: on the land, it goes around the houses; on a house, it leaves the land. A thin line shows what stays. Hold {mode} to paint only the ground one walks on, only the slopes, or everything.', 'O pincel fica no que o traço começou: no terreno, ele contorna as casas; numa casa, ele deixa o terreno. Uma linha fina mostra o que fica como está. Segure {mode} para pintar só o chão que se pisa, só a encosta, ou tudo.'),
        s('To say it block by block, open {blocks}. On the right is each block that is there: click it and choose what it turns into. What has nothing beside it is never painted. With an area marked by the Stake, one click paints all of it.', 'Para dizer bloco por bloco, abra {blocks}. À direita está cada bloco que existe ali: clique nele e escolha no que ele vira. O que não tem nada ao lado nunca é pintado. Com uma área marcada pela Estaca, um clique pinta tudo.'),
        t('Near the paint, the {hit} only takes back. Far from it, it picks a block, and under the aim it says which one. If it was the wrong one, {undo}.', 'Perto da tinta, o {hit} só apaga. Longe dela, ele escolhe um bloco, e embaixo da mira aparece qual. Se escolheu o errado, {undo}.'),
        r('rune_seed'),
        t('Rune of the Seed: hold the {use} and sweep over bare earth. Grass and wild flowers come up, close together in one place and thin in the next. Each costs its own item, or bone meal.', 'Runa da Semente: segure o {use} e passe a mira na terra nua. Nascem mato e flores do campo, juntos num lugar e ralos no outro. Cada planta custa o item dela, ou farinha de osso.'),
        t('Press the {hit} on a plant to choose it, or {sneak} + {mode} for a list. Saplings keep their distance, so each has room to become a tree. {mode} changes how much is sown.', 'Aperte o {hit} numa planta para escolhê-la, ou {sneak} + {mode} para uma lista. As mudas guardam distância, para cada uma ter espaço de virar árvore. {mode} muda o quanto se semeia.'),
        t('The last two ways of {mode} let out a blade: one cuts what grows, the other whole trees as well. All that falls is yours. Crops, and logs with no leaves, stay where they are.', 'Os dois últimos modos do {mode} soltam uma lâmina: um corta o que cresce, o outro também a árvore inteira. Tudo que cai é seu. Lavoura e tronco sem folha ficam onde estão.'),
        l('You can also use another block in what is already drawn:', 'Também dá para usar outro bloco no que já está desenhado:', 'blocks'),
        l('To go from one block to another little by little:', 'Para passar de um bloco a outro aos poucos:', 'gradient')]),
    ('gradient', 'minecraft:gravel', None, 'Gradients', 'Gradientes', [
        t('From one block to another, little by little: sand that turns into grass, a wall that gets darker towards its foot. Where two of them meet there is no stripe, they run into each other.', 'De um bloco a outro, aos poucos: areia que vira grama, um muro que escurece perto do pé. Onde dois se encontram não há faixa, um entra no outro.'),
        s('Pick the blocks with the {hit}, in the order in which they are to come. Under the aim is that order.', 'Escolha os blocos com o {hit}, na ordem em que eles devem vir. Embaixo da mira fica essa ordem.'),
        s('With the Rune of the Moss, {mode} until it says gradient. Hold the {use} where the first block belongs and drag to where the last one belongs.', 'Com a Runa do Musgo, {mode} até aparecer gradiente. Segure o {use} onde vai o primeiro bloco e arraste até onde vai o último.'),
        t('It paints the land, a wall, and what is only drawn, as wide as the brush. Begun inside an area marked with the Stake, it takes all of the area.', 'Pinta o chão, uma parede e o que está só desenhado, na largura do pincel. Começado dentro de uma área marcada com a Estaca, pega a área toda.'),
        s('While you hold, the wheel says how much they mix: only where they meet, or all the way. A block with more parts takes a longer stretch.', 'Enquanto você segura, a roda diz quanto eles se misturam: só onde se encontram, ou o caminho todo. Um bloco com mais partes ocupa um trecho maior.'),
        t('Trails, and the lines and walls of the Compass, can do it too: hold {mode}, and the gradient is at the end of the list. It goes from the first point to the last, in a loop it goes and comes back, and the wheel on the line mixes more or less.', 'Trilhas, e as linhas e paredes do Compasso, também fazem isso: segure {mode}, e o gradiente está no fim da lista. Ele vai do primeiro ponto ao último, na linha fechada vai e volta, e a roda em cima da linha mistura mais ou menos.')]),
    ('mountain', 'rune_mountain', None, 'Mountains and rain', 'Montanhas e chuva', [
        r('rune_mountain'),
        t('Hold the {use} on the ground and look up: a hill rises, with slopes worn by the rain.', 'Segure o {use} no chão e olhe para cima: nasce um morro, com encostas gastas pela chuva.'),
        t('{mode} gives it another shape: a range, which goes from your left to your right; a mesa, flat on top with walls around; a dune, long on your side and steep on the other; or a crater, a rim with a bowl in it.', '{mode} dá outra forma: serra, que vai da sua esquerda à sua direita; mesa, plana em cima e com paredão em volta; duna, comprida do seu lado e íngreme do outro; ou cratera, uma borda com um buraco no meio.'),
        t('{sneak} + wheel, before you begin, changes how wide it is.', '{sneak} + roda, antes de começar, muda a largura.'),
        t('A mountain takes a lot of earth. Read the bill first.', 'Montanha pede muita terra. Leia a conta antes.'),
        h('Hollow inside', 'Oca por dentro'),
        t('To save blocks, hold {mode}: at the end of the list it becomes hollow. Only a skin two blocks thick is put, closed on every side, and the bill says how many blocks you save. The Sprout does it too, and the Plain where it fills.', 'Para poupar blocos, segure {mode}: no fim da lista ela passa a ser oca por dentro. Só uma casca de dois blocos é posta, fechada por todos os lados, e a conta diz quantos blocos você poupa. O Broto também faz isso, e a Planície onde ela enche.'),
        ('o', 'hollow'),
        t('Once built, it is a cave like any other: dig in, and the room is yours. It is dark in there, so put up some torches, or monsters will move in.', 'Depois de pronta, é uma caverna como outra qualquer: cave, e o espaço é seu. Lá dentro é escuro, então ponha umas tochas, ou os monstros se mudam para lá.'),
        r('rune_rain'),
        t('Rune of the Rain: hold the {use} over a slope. The water runs together, digs gullies and leaves the earth at the foot, so it costs almost no blocks: they only change place.', 'Runa da Chuva: segure o {use} sobre uma encosta. A água se junta, cava sulcos e larga a terra no pé, então quase não gasta bloco: eles só mudam de lugar.'),
        t('{mode} goes from drizzle to storm. The last one is a landslide: a wall of earth comes down until it lies at a slope. What you built stays dry.', '{mode} vai da garoa à tempestade. O último é o deslizamento: um paredão de terra desce até virar encosta. O que você construiu fica no lugar.')]),
    ('copy', 'memory_plate', 'remembered', 'Copy, move and save', 'Copiar, mudar, salvar', [
        r('memory_plate'),
        s('Mark the building with the Stake, from the floor to the roof.', 'Marque a construção com a Estaca, do chão ao telhado.'),
        s('With the Memory Plate, the {hit} copies it. {sneak} + {hit} takes it, to move it.', 'Com a Placa de Memória, o {hit} copia. {sneak} + {hit} pega a construção, para mudar de lugar.'),
        s('Aim at the new place and press the {use}. {mode} turns it, {sneak} + {mode} mirrors it.', 'Mire no lugar novo e aperte o {use}. {mode} gira, {sneak} + {mode} espelha.'),
        s('{execute} does the work.', '{execute} faz a obra.'),
        t('Hold the {use} and drag, and the building repeats itself in a row. Drag to the side too, and there are several rows. The wheel sets the gap meanwhile.', 'Segure o {use} e arraste, e a construção se repete em fileira. Arraste também para o lado, e são várias fileiras. A roda, enquanto isso, muda o espaço entre elas.'),
        t('Each one stands on the land it is over. With {sneak} held, all stay as high as the first. Along a wall they also go up.', 'Cada uma fica no chão onde cai. Com {sneak} apertado, todas ficam na altura da primeira. Numa parede, elas também sobem.'),
        t('The last ways of {mode} sow a wood: hold the {use} over the land, and copies come up all over it, each turned its own way. Copy a tree of yours, and make a forest. {sneak} + wheel is the size of the brush.', 'Os últimos modos do {mode} semeiam um bosque: segure o {use} sobre o terreno, e nascem cópias por toda parte, cada uma virada para um lado. Copie uma árvore sua e faça uma floresta. {sneak} + roda é o tamanho do pincel.'),
        t('A copy costs all of its blocks. A move costs only energy.', 'Copiar custa todos os blocos. Mudar custa só energia.'),
        t('Chests, machines and anything that keeps things inside stay where they are.', 'Baús, máquinas e tudo que guarda coisas dentro ficam onde estão.'),
        t('The Plans bookmark saves the building to a file, and opens the ones you download into the schematics folder.', 'O marcador Plantas salva a construção num arquivo e abre as que você baixar na pasta schematics.')]),
    ('stock', 'link', 'linked', 'Base stock: the Link', 'Estoque da base: Elo', [
        r('link'),
        t('The Link ties the book to a chest, or to an Applied Energistics 2 network.', 'O Elo liga o livro a um baú ou a uma rede do Applied Energistics 2.'),
        s('The Link is a page, like the runes: put it on a page bar and choose it.', 'O Elo é uma página, como as runas: ponha numa barra de páginas e escolha ele.'),
        s('Press the {use} on the chest, or on any block of the network: a cable, a terminal, an access point.', 'Aperte o {use} no baú, ou em qualquer bloco da rede: um cabo, um terminal, um ponto de acesso.'),
        t('Or put the book in the slot of a wireless access point, as you do with a wireless terminal.', 'Ou ponha o livro no espaço do ponto de acesso sem fio, como se faz com um terminal sem fio.'),
        t('Now the bill counts what is there, and what does not fit your inventory goes there.', 'Agora a conta soma o que tem lá, e o que não couber no seu inventário vai para lá.'),
        t('With the network, Drafts can also order what is missing. You must be in reach of the access point.', 'Com a rede, a folha Rascunhos também manda fabricar o que falta. É preciso estar no alcance do ponto de acesso.')]),
    ('farm', 'telurite_nest', 'nest', 'Grow telurite', 'Plantar telurita', [
        r('telurite_nest'),
        s('Place the Telurite Nest with air around it. Crystals grow on every side.', 'Coloque o Ninho de Telurita com ar em volta. Os cristais crescem de todos os lados.'),
        s('Wait until they are clusters. Before that they give nothing.', 'Espere virarem agregados. Antes disso eles não dão nada.'),
        s('Break them: 1 or 2 shards each, and more with Fortune.', 'Quebre: 1 ou 2 lascas em cada, e mais com Fortuna.'),
        t('Any machine that breaks blocks can harvest it, and the ones that speed up growth work on it too.', 'Qualquer máquina que quebra blocos pode colher, e as que aceleram o crescimento também funcionam nele.'),
        t('Very rarely, a geode already has a nest inside. Look for the golden heart.', 'Muito de vez em quando, um geodo já tem um ninho dentro. Procure o coração dourado.')]),
    ('covers', 'grimoire_diamond', None, 'Better covers', 'Capas melhores', [
        t('A new cover keeps everything the book already has.', 'A capa nova guarda tudo que o livro já tem.'),
        r('grimoire_diamond'),
        t('Diamond: drafts up to {side1} blocks wide, {capacity1} FE. Each second it places {places1} blocks and breaks {cuts1} with an iron tool.', 'Diamante: rascunhos de até {side1} blocos de largura, {capacity1} FE. Por segundo, coloca {places1} blocos e quebra {cuts1} com ferramenta de ferro.'),
        r('grimoire_netherite'),
        t('Netherite: {side2} blocks wide, {capacity2} FE. It places {places2} and breaks {cuts2}.', 'Netherita: {side2} blocos de largura, {capacity2} FE. Coloca {places2} e quebra {cuts2}.'),
        t('The first one: {side0} blocks wide, {capacity0} FE. It places {places0} and breaks {cuts0}.', 'O primeiro: {side0} blocos de largura, {capacity0} FE. Coloca {places0} e quebra {cuts0}.'),
        l('What goes inside it counts too:', 'O que vai dentro dele também conta:', 'tools', 'faster', 'far', 'fly')]),
    ('monolith', 'monolith', 'delivered', 'The Monolith', 'O Monólito', [
        r('monolith'),
        t('The Monolith does the big works alone, even when you leave.', 'O Monólito faz as obras grandes sozinho, mesmo quando você sai.'),
        s('Give it energy with any cable.', 'Dê energia com qualquer cabo.'),
        s('Put chests touching its base. It takes blocks from them and puts there what it cuts.', 'Encoste baús na base dele. Ele pega os blocos de lá e guarda lá o que corta.'),
        s('Or join it to Applied: put a cable or any other block of the network against it. To do it without cables, choose the Link and press the {use} on the stone: it is tied to the same network as the book.', 'Ou junte com o Applied: encoste um cabo ou outro bloco da rede nele. Para fazer sem cabo, escolha o Elo e aperte o {use} na pedra: ela fica ligada à mesma rede do livro.'),
        s('Draw up to {range} blocks away from it.', 'Desenhe a até {range} blocos dele.'),
        s('With the book open, press the {use} on the Monolith to hand the draft over.', 'Com o livro aberto, aperte o {use} no Monólito para entregar o rascunho.'),
        t('It has {places} places of its own for tools and hourglasses. With no tool there, it uses the ones in your book. If something is missing, it waits.', 'Ele tem {places} espaços próprios para ferramentas e ampulhetas. Sem ferramenta neles, usa as do seu livro. Se faltar alguma coisa, ele espera.'),
        t('It holds {queue} drafts, and does one after the other. Something huge goes in pieces: draw one, hand it over, and draw the next beside it.', 'Ele guarda {queue} rascunhos e faz um depois do outro. Uma coisa gigante vai em pedaços: desenhe um, entregue, e desenhe o próximo ao lado.'),
        r('heart_of_the_mountain'),
        t('With the Heart of the Mountain it takes drafts {heartside} blocks wide instead of {monolithside}, up to {heartrange} blocks away, and is much faster.', 'Com o Coração da Montanha ele aceita rascunhos de {heartside} blocos de largura em vez de {monolithside}, a até {heartrange} blocos dele, e fica bem mais rápido.')]),
    ('trouble', 'minecraft:spyglass', None, 'When it goes wrong', 'Se algo der errado', [
        h('Nothing happens', 'Nada acontece'), t('The book must be open ({book}), with a rune chosen on the bar.', 'O livro precisa estar aberto ({book}), com uma runa escolhida na barra.'),
        h('Blocks are missing', 'Faltam blocos'), t('What ends up buried can be any earth or rock you have. What shows needs the right block.', 'O que fica enterrado pode ser qualquer terra ou pedra que você tenha. O que aparece precisa do bloco certo.'),
        h('The work stopped', 'A obra parou'), t('The message says why: blocks, energy, tools or room. Solve it, and it goes on by itself. Another in the queue may go first.', 'O aviso diz o motivo: blocos, energia, ferramentas ou espaço. Resolva, e ela continua sozinha. Outra da fila pode passar na frente.'),
        h('No tool can break it', 'Nenhuma ferramenta quebra'), t('Put a better one in Tools. The book does not use a tool that is about to break.', 'Ponha uma melhor em Ferramentas. O livro não usa ferramenta que está quase quebrando.'),
        h('There are already two drafts', 'Já existem dois rascunhos'), t('The book keeps two. Close to one, you go on with it; farther than {near} blocks, another begins. Erase the old ones in Drafts.', 'O livro guarda dois. Perto de um, você continua nele; a mais de {near} blocos, começa outro. Apague os antigos em Rascunhos.'),
        h('Some blocks did not move', 'Alguns blocos não mudaram'), t('Chests, machines and protected land have an owner. The land leaves them alone.', 'Baús, máquinas e terrenos protegidos têm dono. A terra não mexe neles.')]),
    ('tools', 'minecraft:iron_pickaxe', None, "The book's tools", 'Ferramentas do livro', [
        s('Put a pickaxe, a shovel and an axe in Tools, on the Pages leaf ({pages}). They break the blocks of your works.', 'Ponha uma picareta, uma pá e um machado em Ferramentas, na folha Páginas ({pages}). São eles que quebram os blocos das suas obras.'),
        t('The book takes the right one for each block. Click the lock under one of them to always use it.', 'O livro pega a certa para cada bloco. Clique no cadeado embaixo de uma delas para usar sempre ela.'),
        t('How fast a work cuts is up to the tool: diamond, netherite and, above all, Efficiency. The number beside the pickaxe, over the places, says how fast. Tools wear down, and the book never uses one that is about to break.', 'Quem manda na velocidade do corte é a ferramenta: diamante, netherita e, mais que tudo, Eficiência. O número ao lado da picareta, em cima dos espaços, diz quanto. Elas se gastam, e o livro nunca usa uma que está quase quebrando.'),
        h('In your own hand', 'Na sua mão'),
        s('With the book open, {tools} goes up from the runes to these tools.', 'Com o livro aberto, {tools} sobe das runas para essas ferramentas.'),
        s('Choose one with the numbers or the wheel: the first place is the best one for each block. The {hit} breaks as always, for no energy.', 'Escolha uma com os números ou a roda: o primeiro lugar é a melhor para cada bloco. O {hit} quebra como sempre, sem gastar energia.'),
        s('{tools} again, and the runes are back.', '{tools} de novo, e as runas voltam.')]),
    ('fly', 'telurite_plume', None, 'Fly with the Plume', 'Voar com a Pluma', [
        r('telurite_plume'),
        s('Put the Plume in Tools, on the Pages leaf ({pages}).', 'Ponha a Pluma em Ferramentas, na folha Páginas ({pages}).'),
        s('With the book open, press {jump} twice, and you fly. {jump} goes up and {sneak} goes down.', 'Com o livro aberto, aperte {jump} duas vezes e você voa. {jump} sobe e {sneak} desce.'),
        t('It takes one of the {places} places. In the air it spends {flight} FE per second; on the ground, nothing. Up there you break blocks as fast as with your feet on the ground.', 'Ela ocupa um dos {places} espaços. No ar gasta {flight} FE por segundo; no chão, nada. Lá em cima você quebra blocos tão depressa quanto com o pé no chão.'),
        t('If the energy ends, or the book closes, it sets you down slowly. Hold {sneak} to come down faster.', 'Se a energia acabar, ou o livro fechar, ela desce com você devagar. Segure {sneak} para descer mais depressa.')]),
    ('far', 'telurite_spyglass', None, 'From afar: Spyglass', 'De longe: a Luneta', [
        r('telurite_spyglass'),
        s('Put the Spyglass in Tools, on the Pages leaf. It works while it is there.', 'Ponha a Luneta em Ferramentas, na folha Páginas. Ela vale enquanto estiver ali.'),
        s('Aim at a block and press the {pick}: one like it goes to your hand.', 'Mire num bloco e aperte o {pick}: um igual vai para a sua mão.'),
        s('Aim far away and press the {use}. It is placed there, up to {handreach} blocks from you, for the block and {place} FE.', 'Mire longe e aperte o {use}. Ele é colocado lá, a até {handreach} blocos de você, pelo preço do bloco e mais {place} FE.'),
        t('From afar the {hit} only takes back what you placed that way, until the book is closed. It breaks nothing else, and opens no door or chest.', 'De longe, o {hit} só tira de volta o que você colocou assim, até o livro fechar. Não quebra mais nada, nem abre porta ou baú.')]),
    ('faster', 'telurite_hourglass', None, 'Faster: Hourglasses', 'Acelerar: Ampulhetas', [
        r('telurite_hourglass'),
        t('Each hourglass makes the book place, paint and move {hourglass}% faster.', 'Cada ampulheta faz o livro colocar, pintar e mover {hourglass}% mais rápido.'),
        s('Put them in a free place of Tools, up to {hourglasses} in each. The Monolith has places like those.', 'Ponha num espaço livre de Ferramentas, até {hourglasses} em cada um. O Monólito tem espaços iguais.'),
        s('The number beside the hourglass, over the places, is how many blocks the book places each second. Point at it to see the reckoning.', 'O número ao lado da ampulheta, em cima dos espaços, é quantos blocos o livro coloca por segundo. Aponte para ele para ver a conta.'),
        t('There are {places} places, for tools, hourglasses and powers. One tool that does the work of three leaves more of them for hourglasses.', 'São {places} espaços, para ferramentas, ampulhetas e poderes. Uma ferramenta que faz o trabalho de três deixa mais espaço para ampulhetas.'),
        l('They do not hurry the cutting. There, the tool is what counts:', 'No corte elas não mandam. Ali, o que conta é a ferramenta:', 'tools')]),
    ('queue', 'minecraft:writable_book', None, 'Queue of works', 'Fila de obras', [
        t('While a work goes on, draw the next thing and press {execute}: it goes to the queue, and the book does one after the other, up to {works}. What you draw begins from the land as it is going to be.', 'Enquanto uma obra anda, desenhe a próxima coisa e aperte {execute}: ela entra na fila, e o livro faz uma depois da outra, até {works}. O que você desenha já parte da terra como ela vai ficar.'),
        t('{blocks} shows the queue: what each work is going to take, in order, and all of them together. There you change the order and the blocks, or take one out. Nothing is paid before its turn.', '{blocks} mostra a fila: o que cada obra vai gastar, em ordem, e todas juntas. Ali você muda a ordem e os blocos, ou tira uma. Nada é pago antes da vez.'),
        t('{cancel} cancels the work that is going on, and the next begins. What is left is a drawing again: {execute} goes on with it from where it was.', '{cancel} cancela a obra que está andando, e a próxima começa. O que falta volta a ser desenho: {execute} continua de onde estava.'),
        t('A work that runs out of something steps aside and waits, and the next one goes first.', 'A obra que fica sem alguma coisa espera de lado, e a próxima passa na frente.')]),
    ('blocks', 'minecraft:bricks', None, 'Change the blocks', 'Trocar os blocos', [
        t('{blocks} opens the list of blocks of the drawing, with what is missing first. Click one and choose another. The whole drawing changes, and {undo} brings it back.', '{blocks} abre a lista de blocos do desenho, com o que falta primeiro. Clique num deles e escolha outro. O desenho inteiro muda, e {undo} volta atrás.'),
        t('The stairs, the slab, the fence and the other shapes of that material go along, each turned as it was. Point at a block, and the strip already shows what they become. One click on the strip, and only that block changes.', 'A escada, a laje, a cerca e as outras peças desse material vão junto, cada uma virada como estava. Aponte para um bloco, e a faixa já mostra o que elas viram. Um clique na faixa, e só aquele bloco troca.'),
        t('In green is what you have enough of, in the bag, in your base or from the cut itself.', 'Em verde fica o que você tem de sobra, na mochila, na base ou no próprio corte.'),
        t('If a block runs out in the middle of a work, change it here too, and the work goes on. The slips beside the leaf lead from one thing to another: the drawing, the rune in your hand and each work.', 'Se um bloco acabar no meio de uma obra, troque por aqui também, e ela continua. As tiras ao lado da folha levam de uma coisa à outra: o desenho, a runa da mão e cada obra.'),
        t('Do not care for some detail? The first on the list is Leave it out: that block is neither put nor asked for, the place stays as it is, and the work goes on without it. What stood on it goes too. What is out stays on the right leaf, and one click brings it back.', 'Não faz questão de um detalhe? O primeiro da lista é Deixar de fora: aquele bloco não é posto nem cobrado, o lugar fica como está, e a obra segue sem ele. O que se apoiava nele sai junto. O que saiu fica na folha direita, e um clique traz de volta.')]),
    ('molds', 'rune_trail', None, 'Road molds', 'Moldes de estrada', [
        t('A mold says how your road is made: floor, kerb, rail, lamp, roof. The Trail repeats it from post to post, on the ground, over it or through it.', 'O molde diz como é a sua estrada: piso, guia, grade, lampião, telhado. A Trilha repete ele de poste em poste, no chão, por cima ou por dentro.'),
        s('Choose the Rune of the Trail and press {sneak} + {mode}: the molds open. Only to change it, {blocks} shows them all as well, and one click will do.', 'Escolha a Runa da Trilha e aperte {sneak} + {mode}: os moldes abrem. Só para trocar, o {blocks} também mostra todos, e basta um clique.'),
        s('On the right leaf, click a model that is ready, such as the street with lamps, and then Use this one.', 'Na folha direita, clique num que já vem pronto, como a rua com lampiões, e depois em Usar este.'),
        s('Each click of the {use} on the land sets a post; click the last one again, and {execute} makes the road. A mold with pillars makes a bridge by itself. The first model goes back to the plain path.', 'Cada clique do {use} no chão finca um poste; clique de novo no último, e {execute} faz a estrada. Molde com pilar vira ponte sozinho. O primeiro da lista volta ao caminho simples.'),
        h('To make your own', 'Para fazer o seu'),
        s('Click the +, or change one that is ready. The left leaf shows the road from behind, cut across. The line of earth is the floor.', 'Clique no +, ou mude um que já vem pronto. A folha esquerda mostra a estrada vista de trás, cortada. A linha de terra é o piso.'),
        s('Choose a block under it and paint: the left button puts, the right one erases, the middle one takes the block that is there.', 'Escolha um bloco embaixo e pinte: o botão esquerdo põe, o direito apaga, o do meio pega o bloco que está ali.'),
        t('For a lamp every so many blocks, turn the wheel over the length, click one of the slices and paint only that one.', 'Para um lampião a cada tantos blocos, gire a roda em cima do comprimento, clique numa das fatias e pinte só ela.'),
        t('Or mark with the Stake a road that already stands, stand at one end looking along it, and click the Stake on the right leaf.', 'Ou marque com a Estaca uma estrada que já existe, fique numa ponta olhando ao longo dela e clique na Estaca da folha direita.')]),
]
leaves = []
for key, icon, adv, en, pt, body in GUIDE:
    b = f'runo.guide.{key}'
    w(b, en, pt)
    out = []
    for n, x in enumerate(body):
        if x[0] in 'tshl':
            w(f'{b}.{n}', x[1], x[2])
            out.append({x[0]: f'{b}.{n}', **({'to': x[3]} if x[0] == 'l' else {})})
        elif x[0] == 'c':
            w(f'{b}.creative', x[1], x[2])
            out.insert(0, {'c': f'{b}.creative'})
        elif x[0] == 'k':
            for name, a, c in x[1]: w(f'{b}.{name}', a, c)
            out.append({'k': [name for name, _, _ in x[1]]})
        else: out.append({x[0]: x[1]})
    leaves.append({'id': key, 'group': next(g[0] for g in GROUPS if key in g[3].split()), 'icon': icon if ':' in icon else 'runo:' + icon, **({'done': 'runo:' + adv} if adv else {}), 'body': out})
for g, en, pt, _ in GROUPS: w('runo.screen.guide.' + g, en, pt)
order = [key for g in GROUPS for key in g[3].split()]
leaves.sort(key=lambda c: order.index(c['id']))
assert [c['id'] for c in leaves] == order, 'a chapter that is in the contents and not in the guide'
assert all(to in order for c in leaves for x in c['body'] for to in x.get('to', [])), 'a line that leads nowhere'

# ---- where the moss paints, one block for another, and what the other button is about to do
w('runo.mask.where', 'Paints: %s', 'Pinta: %s')
w('runo.mask.0', 'automatic', 'automático')
w('runo.mask.1', 'only the ground', 'só o chão')
w('runo.mask.2', 'only the slopes', 'só a encosta')
w('runo.mask.3', 'everything', 'tudo')
w('runo.mask.told.0', 'Begun on the land, it leaves the houses alone; begun on a house, the land', 'Começou no terreno, não mexe nas casas; começou numa casa, não mexe no terreno')
w('runo.mask.told.1', 'What one walks on, and no wall, roof or cliff', 'O que se pisa, sem parede, telhado nem paredão')
w('runo.mask.told.2', 'Where the land is too steep to walk on', 'Onde o terreno é íngreme demais para andar')
w('runo.mask.told.3', 'All that the brush touches, houses as well', 'Tudo que o pincel tocar, casas também')
w('runo.mask.told.pairs', 'The pairs say it, block by block', 'Quem diz são os pares, bloco por bloco')
w('runo.mask.spared', 'stays', 'fica')
w('runo.mask.no_shape', 'no such shape: stays', 'não tem essa forma: fica')
w('runo.pairs.title', 'This turns into that', 'Este vira este')
w('runo.pairs.on', 'pairs: %s', 'pares: %s')
w('runo.pairs.only', 'Paints only these', 'Só pinta estes')
w('runo.pairs.off', 'Kept, not in use', 'Guardado, sem uso')
w('runo.pairs.none', 'Click a block to begin', 'Clique num bloco para começar')
w('runo.pairs.turn_on', 'Paint only the pairs', 'Pintar só os pares')
w('runo.pairs.turn_off', 'Set the pairs aside', 'Deixar os pares de lado')
w('runo.pairs.clear', 'Forget all the pairs', 'Esquecer todos os pares')
w('runo.pairs.nothing', 'Nothing to paint here', 'Nada para pintar aqui')
w('runo.pairs.not_here', 'none here', 'não tem aqui')
w('runo.pairs.mix', 'the mix', 'a mistura')
w('runo.pairs.mix.told', 'Some of the mix, as the moss always does', 'Um bloco da mistura, como o musgo sempre faz')
w('runo.pairs.stays', 'stays', 'fica')
w('runo.pairs.stays.told', 'It is not painted', 'Não é pintado')
w('runo.pairs.becomes', 'It turns into', 'Ele vira')
w('runo.pairs.row.change', 'Click: turn it into something else', 'Clique: virar outra coisa')
w('runo.pairs.row.stays', 'It is not painted. Click: turn it into something', 'Não é pintado. Clique: virar alguma coisa')
w('runo.pairs.row.new', 'Click: choose what it turns into', 'Clique: escolher no que ele vira')
w('runo.pairs.row.drop', 'Right button: let it stay as it is', 'Botão direito: deixar como está')
w('runo.hud.click.rub', 'Take back', 'Apagar')
w('runo.hud.click.pick', '%s into the mix', 'Põe %s na mistura')
w('runo.hud.click.drop', '%s out of the mix', 'Tira %s da mistura')
w('runo.hud.click.forget', 'Empty the mix', 'Esvazia a mistura')
w('runo.hud.click.near', 'Nothing, the drawing is too close', 'Nada, o desenho está perto demais')
w('runo.say.pick_undone', 'Choice undone', 'Escolha desfeita')
w('runo.say.pick_redone', 'Choice redone', 'Escolha refeita')

# ---- the lessons, done on the leaf beside those words: one sentence for each thing to do, and one for when it is over
w('runo.lesson.yours', 'Your turn', 'Sua vez')
w('runo.lesson.done', 'Done!', 'Conseguiu!')
w('runo.lesson.again', 'again', 'de novo')
w('runo.lesson.more', 'Go on', 'Continuar')
LESSONS = {
    'start': [('This hill is in the way. Pass the mouse over it.', 'Este morro está no caminho. Passe o mouse por cima dele.'),
              ('This is Runo: you show how you want it, and the land obeys.', 'Isso é o Runo: você mostra como quer, e a terra obedece.')],
    'shard': [('A geode, cut open. Press the {hit} on the crystals and look for telurite.', 'Um geodo, cortado ao meio. Aperte o {hit} nos cristais e procure a telurita.'),
              ('There it is! Pick it up.', 'Olha ela aí! Pegue.'),
              ('That is how you mine it: only the big crystals have it, about 1 in {chance}.', 'É assim que se minera: só os cristais grandes têm, mais ou menos 1 em cada {chance}.')],
    'book': [('Drag the shard to the book.', 'Arraste a lasca até o livro.'),
             ('It woke up, and it is yours! Press the {hit} to make it float.', 'Ele acordou, e é seu! Aperte o {hit} para ele flutuar.'),
             ('It is open. Press {book} to close it.', 'Está aberto. Aperte {book} para fechar.'),
             ('And {book} again to open it.', 'E {book} de novo para abrir.'),
             ('In the world it wakes up by itself, when you pick up your first shard.', 'No mundo ele acorda sozinho, quando você pega a primeira lasca.')],
    'rune': [('Press {pages} to see the pages of the book.', 'Aperte {pages} para ver as páginas do livro.'),
             ('Drag the rune to the page bar.', 'Arraste a runa para a barra de páginas.'),
             ('Now drag the pickaxe to the tools: it is what breaks the blocks.', 'Agora leve a picareta para as ferramentas: é ela que quebra os blocos.'),
             ('Press {one} to choose the first page.', 'Aperte {one} para escolher a primeira página.'),
             ('The rune turned into a tool, and it is in your hand. Each one has its own.', 'A runa virou uma ferramenta na sua mão. Cada runa tem a sua.')],
    'energy': [('The book is empty. Press the {use} to give it a shard.', 'O livro está vazio. Aperte o {use} para dar uma lasca a ele.'),
               ('This hill asks for energy up to the mark. Give it more.', 'Este morro pede energia até a marca. Dê mais.'),
               ('Each block spends a little. If it runs out, the work stops and goes on later.', 'Cada bloco gasta um pouco. Se acabar, a obra para e continua depois.')],
    'draw': [('Hold the {use} on the flat ground and sweep over the hill.', 'Segure o {use} no chão plano e passe por cima do morro.'),
             ('Red goes away, blue comes in. Now hold {sneak} and turn the wheel, to change the brush.', 'Vermelho sai, azul entra. Agora segure {sneak} e gire a roda, para mudar o pincel.'),
             ('Too much? Hold the {hit} over the drawing to take some of it back.', 'Passou do ponto? Segure o {hit} em cima do desenho para subtrair.'),
             ('Made a mistake? Press {undo} to undo it all.', 'Errou? Aperte {undo} para desfazer tudo.'),
             ('Drawing is free, and nothing has changed in the world yet.', 'Desenhar é de graça, e nada mudou no mundo ainda.')],
    'work': [('The drawing is ready. Press {execute} to do the work.', 'O desenho está pronto. Aperte {execute} para executar.'),
             ('Block by block. What comes out here fills what is missing there.', 'Bloco por bloco. O que sai daqui preenche o que falta ali.'),
             ('Changed your mind? Press {undo}.', 'Mudou de ideia? Aperte {undo}.'),
             ('The blocks came back, the energy did not. Now it is up to you, out there!', 'Os blocos voltaram, a energia não. Agora é com você, lá fora!')],
    'farm': [('Press the {hit} on the crystals that are fully grown.', 'Aperte o {hit} nos cristais que já cresceram.'),
             ('They grow again, as long as the nest has air around it.', 'Eles crescem de novo, se o ninho tiver ar em volta.')],
    'covers': [('Press the {hit} to give it a diamond cover.', 'Aperte o {hit} para dar uma capa de diamante a ele.'), ('And now a netherite one.', 'E agora uma de netherita.'),
               ('Everything that was inside is still there.', 'Tudo que estava dentro continua lá.')],
    'tools': [('{tools}: up from the runes to the tools.', '{tools}: das runas para as ferramentas.'),
              ('The pickaxe of the book is in your hand. Hold the {hit} on the rocks.', 'A picareta do livro está na sua mão. Segure o {hit} nas pedras.'),
              ('What you broke is yours, and the pickaxe never left the book.', 'O que você quebrou é seu, e a picareta nem saiu do livro.')],
    'fly': [('The Plume is in the book. Press {jump} twice, quickly.', 'A Pluma está no livro. Aperte {jump} duas vezes, depressa.'),
            ('You fly! Hold {jump} to go up to the light.', 'Você voa! Segure {jump} para subir até a luz.'),
            ('And hold {sneak} to come down.', 'E segure {sneak} para descer.'),
            ('While the book is open, the sky is yours.', 'Enquanto o livro estiver aberto, o céu é seu.')],
    'far': [('A block in your hand, and the Spyglass in the book. Press the {use} on the other side of the water.', 'Um bloco na sua mão, e a Luneta no livro. Aperte o {use} do outro lado da água.'),
            ('It went there by itself! Now the {hit} on it, to take it back.', 'Ele foi sozinho! Agora o {hit} nele, para tirar de volta.'),
            ('From afar, only what you placed that way comes back.', 'De longe, só volta o que você colocou assim.')],
    'faster': [('The book lays the same floor again and again. Drag some hourglasses to a free place.', 'O livro faz o mesmo piso, de novo e de novo. Arraste umas ampulhetas para um espaço livre.'),
               ('Look at the number. Now the others.', 'Olhe o número. Agora as outras.'),
               ('The same floor, in far less time. They hurry what is placed, painted and moved.', 'O mesmo piso, em bem menos tempo. Elas apressam o que se coloca, pinta e move.')],
    'queue': [('Two hills. The first is already drawn: press {execute}.', 'Dois morros. O primeiro já está desenhado: aperte {execute}.'),
              ('While that goes on, hold the {use} and sweep over the other.', 'Enquanto isso anda, segure o {use} e passe por cima do outro.'),
              ('{execute} again, and this one goes to the queue.', '{execute} de novo, e este vai para a fila.'),
              ('One after the other, and you wait for neither.', 'Um depois do outro, e você não espera por nenhum.'),
              ('{blocks} shows the queue. There you change the order, or take one out.', '{blocks} mostra a fila. Ali você muda a ordem, ou tira uma.')],
    'blocks': [('This wall is drawn, and you have no bricks. Press {blocks}.', 'Este muro está desenhado, e você não tem tijolos. Aperte {blocks}.'),
               ('Click one that you have enough of, in green. Its stairs and slabs go along.', 'Clique num que você tem de sobra, em verde. A escada e a laje dele vão junto.'),
               ('The whole drawing changed, each piece turned as it was, and nothing was paid yet.', 'O desenho inteiro trocou, cada peça virada como estava, e nada foi pago ainda.')],
    'loft': [('A roof from the low wall to the tall one. Click on both ends of the low wall.', 'Um telhado do muro baixo até o alto. Clique nas duas pontas do muro baixo.'),
             ('Click on the last point once more: this line is done.', 'Clique mais uma vez no último ponto: esta linha está pronta.'),
             ('Now the other one: click on both ends of the tall wall, and see what follows the aim.', 'Agora a outra: clique nas duas pontas do muro alto, e veja o que acompanha a mira.'),
             ('Turn the wheel, if you like: it swells. Then one more click on the last point.', 'Gire a roda, se quiser: ela estufa. Depois, mais um clique no último ponto.'),
             ('From one line to the other, without a hole. {execute} builds it.', 'De uma linha até a outra, sem buraco. {execute} constrói.')],
    'gradient': [('Snow, stone and deepslate are picked already, in that order. Hold the {use} on the lit place and drag to the other one.', 'Neve, pedra e ardosiabissal já estão escolhidas, nessa ordem. Segure o {use} no lugar aceso e arraste até o outro.'),
                 ('Do not let go: turn the wheel. They mix more, or only where they meet.', 'Não solte: gire a roda. Eles se misturam mais, ou só onde se encontram.'),
                 ('Let go, and it is drawn.', 'Solte, e está desenhado.'),
                 ('The first block at the start, the last one at the end, and no stripe between them.', 'O primeiro bloco no começo, o último no fim, e nenhuma faixa entre eles.')],
    'line': [('Three clicks made this trail. Hold the {use} on the lit point and drag it.', 'Três cliques fizeram esta trilha. Segure o {use} no ponto aceso e arraste.'),
             ('Now turn the wheel over it. It goes up, and the trail with it.', 'Agora gire a roda em cima dele. Ele sobe, e a trilha vai junto.'),
             ('Click on the line, between two points.', 'Clique na linha, entre dois pontos.'),
             ('One more point! To end the line, click on the last one.', 'Mais um ponto! Para terminar a linha, clique no último.'),
             ('It is drawn, and still alive: every point can be changed until {execute}.', 'Está desenhada, e continua viva: todo ponto pode mudar até o {execute}.')],
    'molds': [('A road, seen from behind. Paint the floor with the {hit}, on the lit places.', 'Uma estrada, vista de trás. Pinte o piso com o {hit}, nas casas acesas.'),
              ('Now choose the fence, beside it, and paint one at the edge.', 'Agora escolha a cerca, ao lado, e pinte uma na beirada.'),
              ('Hold the {use} at one end of the land and let go at the other.', 'Segure o {use} numa ponta do terreno e solte na outra.'),
              ('Your mold became a road. You can paint another and try again.', 'O seu molde virou estrada. Dá para pintar outro e tentar de novo.')],
}
for key, said in LESSONS.items():
    for n, x in enumerate(said): w(f'runo.lesson.{key}.{n}', *x)
w('runo.lesson.shard.small', 'Too small: it gives nothing. Let it grow.', 'Pequeno demais: não dá nada. Deixe crescer.')
w('runo.lesson.shard.none', 'Only amethyst this time. Try another big one.', 'Desta vez, só ametista. Tente outro grande.')

os.makedirs(OUT, exist_ok=True)
for n, name in enumerate(('en_us', 'pt_br')):
    with open(os.path.join(OUT, name + '.json'), 'w', encoding='utf-8') as f:
        json.dump({k: v[n] for k, v in W.items()}, f, ensure_ascii=False, indent=2)
        f.write('\n')
with open(os.path.join(OUT, '..', 'diary.json'), 'w', encoding='utf-8') as f:
    json.dump([{'id': c[0], 'advancement': 'runo:' + c[3], 'story': len(c[6]), 'how': len(c[8]), 'items': ['runo:' + x for x in c[10]]} for c in CH], f, indent=2)
with open(os.path.join(OUT, '..', 'guide.json'), 'w', encoding='utf-8') as f:
    json.dump(leaves, f, indent=1)

# ---- everybody else's words
bad = 0
marks = lambda v: sorted(re.findall(r'%(?:\d+\$)?s|%%|\{\w+\}', v))
for name in sorted(os.listdir(OUT)):
    if name in ('en_us.json', 'pt_br.json'): continue
    with open(os.path.join(OUT, name), encoding='utf-8') as f: P = json.load(f, object_pairs_hook=list)
    L = dict(P)
    wrong = [f'{k}: missing' for k in W if k not in L] + [f'{k}: nobody uses it' for k in L if k not in W] + [f'{k}: said twice' for k in L if [q for q, _ in P].count(k) > 1]
    wrong += [f'{k}: {marks(W[k][0])} became {marks(L[k])}' for k in W if k in L and marks(W[k][0]) != marks(L[k])]
    bad += len(wrong)
    print(name, 'ok' if not wrong else f'{len(wrong)} wrong', *wrong[:40], sep='\n  ' if wrong else ' ')
for k, (en, pt) in W.items():
    if marks(en) != marks(pt):
        bad += 1
        print(k, marks(en), marks(pt))
print(len(W), 'words')
sys.exit(1 if bad else 0)
