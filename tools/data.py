#!/usr/bin/env python3
"""Writes the JSON the game reads (models, recipes, loot, tags, advancements, sounds). Run it after changing something here."""
import json, os, shutil
import sound
R = os.path.join(os.path.dirname(os.path.abspath(__file__)), '..', 'src', 'generated', 'resources')
shutil.rmtree(R, ignore_errors=True)
T = 'runo:'


def put(path, obj):
    p = os.path.join(R, path + '.json')
    os.makedirs(os.path.dirname(p), exist_ok=True)
    with open(p, 'w', encoding='utf-8') as f:
        json.dump(obj, f, ensure_ascii=False, indent=2)
        f.write('\n')


def asset(path, obj): put('assets/runo/' + path, obj)
def data(path, obj): put('data/runo/' + path, obj)


PAGES = ['plumb', 'stake', 'rune_plain', 'rune_wind', 'rune_slope', 'rune_sprout', 'rune_well', 'rune_moss', 'memory_plate', 'link', 'rune_river', 'rune_mountain', 'rune_pebble', 'rune_compass', 'rune_trail', 'rune_seed', 'rune_rain', 'rune_tide']
BOOKS = ['grimoire', 'grimoire_diamond', 'grimoire_netherite']
PRIMER = 'apprentice_grimoire'
BUDS = ['small_telurite_bud', 'medium_telurite_bud', 'large_telurite_bud', 'telurite_cluster']

# ---- models
for i in PAGES + ['telurite_shard', 'heart_of_the_mountain', 'telurite_hourglass', 'telurite_plume', 'telurite_spyglass']:
    m = {'parent': 'item/generated', 'textures': {'layer0': f'{T}item/{i}'}}
    asset(f'models/item/{i}', m)
for i in BOOKS + [PRIMER]:
    # Flat in menus, a real book everywhere else: the renderer picks.
    asset(f'models/item/{i}', {'parent': 'builtin/entity', 'gui_light': 'front', 'display': {
        'thirdperson_righthand': {'rotation': [0, 0, 0], 'translation': [0, 3, 1], 'scale': [.85, .85, .85]},
        'thirdperson_lefthand': {'rotation': [0, 0, 0], 'translation': [0, 3, 1], 'scale': [.85, .85, .85]},
        'firstperson_righthand': {'rotation': [0, -70, 12], 'translation': [1.5, 4, 1], 'scale': [.75, .75, .75]},
        'firstperson_lefthand': {'rotation': [0, -70, 12], 'translation': [1.5, 4, 1], 'scale': [.75, .75, .75]},
        'ground': {'translation': [0, 3, 0], 'scale': [.6, .6, .6]}, 'fixed': {'rotation': [0, 180, 0], 'scale': [1.1, 1.1, 1.1]}}})
    asset(f'models/item/{i}_flat', {'parent': 'item/generated', 'textures': {'layer0': f'{T}item/{i}'}})
asset('models/block/telurite_block', {'parent': 'block/cube_all', 'textures': {'all': f'{T}block/telurite_block'}})
SIDES = ['north', 'south', 'east', 'west', 'up', 'down']


def shining(n): return {'block_light': n, 'ambient_occlusion': False}


# The stone, and over it what shines by itself.
asset('models/block/telurite_nest', {'parent': 'block/block', 'render_type': 'cutout', 'textures': {'all': f'{T}block/telurite_nest', 'glow': f'{T}block/telurite_nest_glow', 'particle': f'{T}block/telurite_nest'}, 'elements': [
    {'from': [0, 0, 0], 'to': [16, 16, 16], **more, 'faces': {s: {'texture': t, 'uv': [0, 0, 16, 16], 'cullface': s} for s in SIDES}} for t, more in (('#all', {}), ('#glow', {'shade': False, 'forge_data': shining(15)}))]})
for b in ['telurite_block', 'telurite_nest']:
    asset(f'models/item/{b}', {'parent': f'{T}block/{b}'})
    asset(f'blockstates/{b}', {'variants': {'': [{'model': f'{T}block/{b}', 'y': y} for y in (0, 90, 180, 270)]}})
ROT = {'up': {}, 'down': {'x': 180}, 'north': {'x': 90}, 'south': {'x': 90, 'y': 180}, 'west': {'x': 90, 'y': 270}, 'east': {'x': 90, 'y': 90}}
for b in BUDS:
    asset(f'models/block/{b}', {'parent': 'block/cross', 'render_type': 'cutout', 'textures': {'cross': f'{T}block/{b}'}})
    asset(f'models/item/{b}', {'parent': 'item/generated', 'textures': {'layer0': f'{T}block/{b}'}})
    asset(f'blockstates/{b}', {'variants': {f'facing={d}': {'model': f'{T}block/{b}', **r} for d, r in ROT.items()}})

# A full grown amethyst cluster is the one that hides telurite, and it shows: the picture of the game, or of whatever resource pack, with drops of gold over it.
CROSS = [([.8, 0, 8], [15.2, 16, 8], ('north', 'south')), ([8, 0, .8], [8, 16, 15.2], ('west', 'east'))]
put('assets/minecraft/models/block/amethyst_cluster', {'ambientocclusion': False, 'render_type': 'cutout', 'textures': {'cross': 'minecraft:block/amethyst_cluster', 'flecks': f'{T}block/amethyst_flecks', 'particle': '#cross'}, 'elements': [
    {'from': a, 'to': b, 'shade': False, 'rotation': {'origin': [8, 8, 8], 'axis': 'y', 'angle': 45, 'rescale': True}, **more, 'faces': {s: {'texture': t, 'uv': [0, 0, 16, 16]} for s in faces}}
    for t, more in (('#cross', {}), ('#flecks', {'forge_data': shining(11)})) for a, b, faces in CROSS]})
put('assets/minecraft/models/item/amethyst_cluster', {'parent': 'item/generated', 'textures': {'layer0': 'minecraft:block/amethyst_cluster', 'layer1': f'{T}block/amethyst_flecks'}, 'display': {'head': {'translation': [0, 14, -5]}}})


def box(a, b, tex, faces='nsewud', uv=None, cull=()):
    names = dict(n='north', s='south', e='east', w='west', u='up', d='down')
    f = {}
    for k in faces:
        n = names[k]
        side = uv or ([a[0], 16 - b[1], b[0], 16 - a[1]] if k in 'ns' else [a[2], 16 - b[1], b[2], 16 - a[1]] if k in 'ew' else [a[0], a[2], b[0], b[2]])
        f[n] = {'texture': '#' + (tex if isinstance(tex, str) else tex.get(k, tex['*'])), 'uv': side}
        if k in cull: f[n]['cullface'] = n
    return {'from': a, 'to': b, 'faces': f}


stone = {'stone': f'{T}block/monolith_stone', 'rune': f'{T}block/monolith_rune', 'top': f'{T}block/monolith_top', 'copper': f'{T}block/monolith_copper', 'particle': f'{T}block/monolith_stone'}
asset('models/block/monolith_0', {'parent': 'block/block', 'textures': stone, 'elements': [
    box([0, 0, 0], [16, 2, 16], {'*': 'stone', 'u': 'top'}, cull=('d',)), box([1, 2, 1], [15, 4, 15], {'*': 'copper', 'u': 'top'}),
    box([3, 4, 3], [13, 16, 13], 'rune', 'nsew'), box([2, 4, 2], [4, 9, 4], 'copper'), box([12, 4, 2], [14, 9, 4], 'copper'), box([2, 4, 12], [4, 9, 14], 'copper'), box([12, 4, 12], [14, 9, 14], 'copper')]})
asset('models/block/monolith_1', {'parent': 'block/block', 'textures': stone, 'elements': [box([3, 0, 3], [13, 16, 13], 'rune', 'nsew')]})
asset('models/block/monolith_2', {'parent': 'block/block', 'textures': stone, 'elements': [
    box([3, 0, 3], [13, 4, 13], 'stone', 'nsew'), box([2, 4, 2], [14, 6, 14], {'*': 'copper', 'u': 'top', 'd': 'stone'}), box([4, 6, 4], [12, 8, 12], {'*': 'stone', 'u': 'top'}, 'nsewu')]})
asset('blockstates/monolith', {'variants': {f'part={i}': {'model': f'{T}block/monolith_{i}'} for i in range(3)}})
asset('models/item/monolith', {'parent': 'block/block', 'textures': stone, 'display': {
    'gui': {'rotation': [22, 45, 0], 'translation': [0, -4.2, 0], 'scale': [.4, .4, .4]}, 'ground': {'translation': [0, 2, 0], 'scale': [.2, .2, .2]},
    'thirdperson_righthand': {'rotation': [75, 45, 0], 'translation': [0, 0, 0], 'scale': [.28, .28, .28]}, 'firstperson_righthand': {'rotation': [0, 45, 0], 'translation': [0, -2, 0], 'scale': [.3, .3, .3]},
    'firstperson_lefthand': {'rotation': [0, 225, 0], 'translation': [0, -2, 0], 'scale': [.3, .3, .3]}, 'fixed': {'translation': [0, -5, 0], 'scale': [.4, .4, .4]}}, 'elements': [
    box([0, 0, 0], [16, 2, 16], {'*': 'stone', 'u': 'top'}), box([1, 2, 1], [15, 4, 15], {'*': 'copper', 'u': 'top'}), box([3, 4, 3], [13, 16, 13], 'rune', 'nsew'),
    box([3, 16, 3], [13, 32, 13], 'rune', 'nsew', uv=[3, 0, 13, 16]), box([2, 30, 2], [14, 32, 14], {'*': 'copper', 'u': 'top'}, uv=[2, 2, 14, 14])]})

# ---- particles and sounds
asset('particles/telurite_spark', {'textures': [f'{T}spark_{i}' for i in range(4)]})
asset('particles/glyph', {'textures': [f'{T}glyph_{i}' for i in range(8)]})


# The files and which there are come from tools/sound.py. A sound that has no line of its own for those who read instead of listening borrows one.
SAID = {'grimoire.leaf_next': 'grimoire.page', 'grimoire.leaf_back': 'grimoire.page', 'grimoire.erase': 'grimoire.close', 'grimoire.mirror': 'grimoire.stake', 'work.rewind': 'work.start', 'work.deliver': 'work.start', 'work.done': 'work.finish', **{f'work.start_{m}': 'work.start' for m in ('dance', 'procession', 'chase', 'morning')},
        **{f'grimoire.draw_{r}': 'grimoire.draw' for r in sound.RUNES}}
SILENT = {'grimoire.aloft', 'grimoire.note', 'grimoire.write', 'grimoire.queued', 'grimoire.touch', 'grimoire.refuse', 'work.note', 'lesson.done', 'work.turn', *(m.replace('/', '.') for m in sound.MUSIC), *(f'grimoire.brush_{r}' for r in sound.HELD), *(f'grimoire.tone_{w}' for w in sound.TONES)}
FAR = {'work.cut': 64, 'work.land': 64, 'work.note': 64, 'monolith.hum': 20, **{f'grimoire.tone_{w}': 64 for w in sound.TONES}}  # blocks away; 16 for the rest. Whoever draws a hill stands far from it
S = {}
for path, (_, _, many, ears) in sound.ALL.items():
    k = path.replace('/', '.')
    more = {'attenuation_distance': FAR[k]} if k in FAR else {}
    for end in ('', '_wide') if ears == sound.BOTH else ('',):
        files = [f'runo:{path}{n + 1 if many > 1 else ""}{end}' for n in range(many)]
        S[k + end] = ({} if k in SILENT else {'subtitle': 'subtitles.runo.' + SAID.get(k, k)}) | {'sounds': [{'name': f} | more if more else f for f in files]}
        # Those the game picks one by one, for the same recording never to come twice in a row.
        if k.startswith(('grimoire.draw_', 'grimoire.brush_', 'grimoire.rise', 'grimoire.alight', 'grimoire.far', 'grimoire.queued')):
            for n, f in enumerate(files): S[f'{k}{end}.{n}'] = {**S[k + end], 'sounds': [f]}
asset('sounds', S)

# ---- recipes
FORGE = {'copper': {'tag': 'forge:ingots/copper'}, 'steel': None}


def shaped(name, rows, keys, out=None, n=1, kind='minecraft:crafting_shaped'):
    data(f'recipes/{name}', {'type': kind, 'category': 'misc', 'pattern': rows, 'key': keys, 'result': {'item': out or T + name, 'count': n}})


def i(n): return {'item': n if ':' in n else 'minecraft:' + n}
def t(n): return {'tag': n}


SH = i(T + 'telurite_shard')
CU = t('forge:ingots/copper')
data(f'recipes/{PRIMER}', {'type': 'minecraft:crafting_shapeless', 'category': 'misc', 'ingredients': [i('book'), i('amethyst_shard')], 'result': {'item': T + PRIMER}})
data('recipes/grimoire', {'type': 'minecraft:crafting_shapeless', 'category': 'misc', 'ingredients': [i(T + PRIMER), SH], 'result': {'item': T + 'grimoire'}})
shaped('grimoire_diamond', ['SDS', 'DGD', 'SDS'], {'S': SH, 'D': t('forge:gems/diamond'), 'G': i(T + 'grimoire')}, kind=T + 'cover')
shaped('grimoire_netherite', ['SSS', 'SGS', 'SNS'], {'S': SH, 'N': t('forge:ingots/netherite'), 'G': i(T + 'grimoire_diamond')}, kind=T + 'cover')
shaped('plumb', [' L ', 'CSC'], {'L': t('forge:string'), 'C': CU, 'S': SH})
shaped('stake', ['SW', '/ ', '/ '], {'S': SH, 'W': i('red_wool'), '/': t('forge:rods/wooden')})
THEME = {'plain': i('smooth_stone_slab'), 'wind': t('forge:feathers'), 'slope': i('stone_stairs'), 'sprout': t('minecraft:saplings'), 'well': i('bucket'), 'moss': i('moss_block'), 'river': i('clay_ball'), 'mountain': t('forge:cobblestone/deepslate'), 'pebble': t('forge:gravel'), 'compass': i('compass'), 'trail': i('leather_boots'), 'seed': t('forge:seeds'), 'rain': i('pointed_dripstone'), 'tide': i('kelp')}
for k, v in THEME.items():
    late = k in ('river', 'mountain', 'tide')
    shaped('rune_' + k, ['STS', 'SRS'] if late else [' T ', 'SRS'], {'S': SH, 'R': i('smooth_stone'), 'T': v})
shaped('memory_plate', ['CSC', 'SBS', 'CSC'], {'C': CU, 'S': SH, 'B': i('book')})
shaped('link', ['S  ', ' H ', ' PS'], {'S': SH, 'H': i('chain'), 'P': t('forge:ender_pearls')})
shaped('telurite_block', ['SSS', 'SSS', 'SSS'], {'S': SH})
data('recipes/telurite_shard', {'type': 'minecraft:crafting_shapeless', 'category': 'misc', 'ingredients': [i(T + 'telurite_block')], 'result': {'item': T + 'telurite_shard', 'count': 9}})
shaped('telurite_nest', ['ASA', 'S S', 'ASA'], {'S': SH, 'A': i('amethyst_block')})
data('recipes/monolith', {'type': 'forge:conditional', 'recipes': [
    {'conditions': [{'type': 'forge:not', 'value': {'type': 'forge:tag_empty', 'tag': 'forge:ingots/steel'}}],
     'recipe': {'type': 'minecraft:crafting_shaped', 'category': 'misc', 'pattern': ['CTC', 'BOB', 'BOB'], 'key': {'C': CU, 'T': i(T + 'telurite_block'), 'B': t('forge:ingots/steel'), 'O': i('obsidian')}, 'result': {'item': T + 'monolith'}}},
    {'conditions': [{'type': 'forge:true'}],
     'recipe': {'type': 'minecraft:crafting_shaped', 'category': 'misc', 'pattern': ['CTC', 'BOB', 'BOB'], 'key': {'C': CU, 'T': i(T + 'telurite_block'), 'B': t('forge:storage_blocks/iron'), 'O': i('obsidian')}, 'result': {'item': T + 'monolith'}}}]})
shaped('heart_of_the_mountain', ['STS', 'TNT', 'SXS'], {'S': SH, 'T': i(T + 'telurite_block'), 'N': i('nether_star'), 'X': t('forge:ingots/netherite')})

shaped('telurite_hourglass', ['DTD', 'GCG', 'DTD'], {'D': t('forge:gems/diamond'), 'T': i(T + 'telurite_block'), 'G': t('forge:glass'), 'C': i('clock')})
shaped('telurite_plume', ['MTM', 'NHN', 'XTX'], {'M': i('phantom_membrane'), 'T': i(T + 'telurite_block'), 'N': i('nether_star'), 'H': i(T + 'heart_of_the_mountain'), 'X': t('forge:ingots/netherite')})
shaped('telurite_spyglass', ['PTP', 'DSD', 'PTP'], {'P': t('forge:ender_pearls'), 'T': i(T + 'telurite_block'), 'D': t('forge:gems/diamond'), 'S': i('spyglass')})

# ---- loot
SILK = {'condition': 'minecraft:match_tool', 'predicate': {'enchantments': [{'enchantment': 'minecraft:silk_touch', 'levels': {'min': 1}}]}}


def self_drop(b, cond=None):
    data(f'loot_tables/blocks/{b}', {'type': 'minecraft:block', 'pools': [{'rolls': 1, 'entries': [{'type': 'minecraft:item', 'name': T + b}], 'conditions': cond or [{'condition': 'minecraft:survives_explosion'}]}]})


for b in ['telurite_block', 'telurite_nest']: self_drop(b)
self_drop('monolith', [{'condition': 'minecraft:block_state_property', 'block': T + 'monolith', 'properties': {'part': '0'}}])
for b in BUDS[:3]: self_drop(b, [SILK])
data('loot_tables/blocks/telurite_cluster', {'type': 'minecraft:block', 'pools': [{'rolls': 1, 'entries': [{'type': 'minecraft:alternatives', 'children': [
    {'type': 'minecraft:item', 'name': T + 'telurite_cluster', 'conditions': [SILK]},
    {'type': 'minecraft:item', 'name': T + 'telurite_shard', 'functions': [{'function': 'minecraft:set_count', 'count': {'type': 'minecraft:uniform', 'min': 1, 'max': 2}}, {'function': 'minecraft:apply_bonus', 'enchantment': 'minecraft:fortune', 'formula': 'minecraft:ore_drops'}, {'function': 'minecraft:explosion_decay'}]}]}]}]})
data('loot_modifiers/shard', {'type': T + 'shard', 'conditions': [{'condition': 'forge:loot_table_id', 'loot_table_id': 'minecraft:blocks/amethyst_cluster'}]})
put('data/forge/loot_modifiers/global_loot_modifiers', {'replace': False, 'entries': [T + 'shard']})

# ---- the world: now and then a geode has a nest of its own. How often is in the server config
data('worldgen/configured_feature/telurite_nest', {'type': T + 'telurite_nest', 'config': {}})
data('worldgen/placed_feature/telurite_nest', {'feature': T + 'telurite_nest', 'placement': []})
data('forge/biome_modifier/telurite_nest', {'type': 'forge:add_features', 'biomes': '#minecraft:is_overworld', 'features': T + 'telurite_nest', 'step': 'underground_decoration'})  # geodes come before it, in local_modifications

# ---- tags
def tag(path, values): put(f'data/{path}', {'replace': False, 'values': values})
def opt(x): return {'id': x, 'required': False}


tag('minecraft/tags/blocks/mineable/pickaxe', [T + b for b in ['telurite_block', 'telurite_nest', 'monolith'] + BUDS])
tag('minecraft/tags/blocks/needs_stone_tool', [T + 'monolith'])
tag('ae2/tags/blocks/growth_acceleratable', [T + 'telurite_nest'])
tag('ae2/tags/blocks/blacklisted/annihilation_plane', [T + b for b in BUDS[:3]]) # a young crystal drops nothing, and a plane always has room for nothing: it would never let one grow
for kind, blocks in (('budding', ['telurite_nest']), ('buds', BUDS[:3]), ('clusters', BUDS[3:])):  # the names every mod about crystals looks for: accelerators, harvesters
    for of in ('blocks', 'items'): tag(f'forge/tags/{of}/{kind}', [T + b for b in blocks])
tag('create/tags/blocks/movable_empty_collider', [])
tag('curios/tags/items/charm', [T + b for b in BOOKS])
tag('minecraft/tags/items/bookshelf_books', [T + b for b in BOOKS + [PRIMER]])
tag('forge/tags/items/gems/telurite', [T + 'telurite_shard'])
tag('forge/tags/items/gems', ['#forge:gems/telurite'])
tag('forge/tags/blocks/storage_blocks/telurite', [T + 'telurite_block'])
tag('forge/tags/items/storage_blocks/telurite', [T + 'telurite_block'])
tag('runo/tags/items/grimoires', [T + b for b in BOOKS])
tag('runo/tags/items/runes', [T + b for b in PAGES if b.startswith('rune')])
tag('runo/tags/blocks/growth', ['#minecraft:leaves', '#minecraft:logs', '#minecraft:saplings', '#minecraft:flowers', '#minecraft:crops', '#minecraft:cave_vines', 'minecraft:bamboo', 'minecraft:sugar_cane',
    'minecraft:cactus', 'minecraft:vine', 'minecraft:glow_lichen', 'minecraft:moss_carpet', 'minecraft:snow', 'minecraft:brown_mushroom_block', 'minecraft:red_mushroom_block', 'minecraft:mushroom_stem',
    'minecraft:pumpkin', 'minecraft:melon', 'minecraft:cocoa', 'minecraft:bee_nest', 'minecraft:big_dripleaf', 'minecraft:big_dripleaf_stem', 'minecraft:small_dripleaf', 'minecraft:mangrove_roots', 'minecraft:chorus_plant', 'minecraft:chorus_flower'])
tag('runo/tags/blocks/topsoil', ['minecraft:grass_block', 'minecraft:podzol', 'minecraft:mycelium', 'minecraft:dirt_path', 'minecraft:farmland'])
tag('runo/tags/blocks/natural', ['#runo:topsoil', '#minecraft:dirt', '#minecraft:sand', '#minecraft:base_stone_overworld', '#minecraft:base_stone_nether', '#minecraft:terracotta', '#minecraft:nylium', '#forge:gravel', '#forge:sandstone', '#forge:ores',
    '#minecraft:snow', '#minecraft:ice', '#forge:cobblestone', '#forge:end_stones', 'minecraft:clay', 'minecraft:mud', 'minecraft:moss_block', 'minecraft:calcite', 'minecraft:dripstone_block', 'minecraft:smooth_basalt', 'minecraft:obsidian', 'minecraft:magma_block',
    'minecraft:soul_sand', 'minecraft:soul_soil', 'minecraft:sculk', 'minecraft:packed_mud', 'minecraft:amethyst_block', 'minecraft:powder_snow'])
tag('runo/tags/blocks/earth', ['#runo:topsoil', '#minecraft:dirt', '#minecraft:sand', '#minecraft:nylium', '#forge:gravel', 'minecraft:clay', 'minecraft:mud', 'minecraft:soul_sand', 'minecraft:soul_soil', 'minecraft:sculk'])  # of the land, wherever it is
tag('runo/tags/blocks/worked', ['#forge:cobblestone', 'minecraft:smooth_sandstone', 'minecraft:cut_sandstone', 'minecraft:chiseled_sandstone', 'minecraft:smooth_red_sandstone', 'minecraft:cut_red_sandstone', 'minecraft:chiseled_red_sandstone', 'minecraft:packed_mud'])  # natural by what it is of, but nobody finds a wall of it
tag('runo/tags/blocks/filler', ['minecraft:dirt', 'minecraft:coarse_dirt', 'minecraft:cobblestone', 'minecraft:cobbled_deepslate', 'minecraft:stone', 'minecraft:deepslate', 'minecraft:andesite', 'minecraft:diorite', 'minecraft:granite', 'minecraft:tuff',
    'minecraft:netherrack', 'minecraft:blackstone', 'minecraft:basalt', 'minecraft:end_stone', 'minecraft:mud', 'minecraft:calcite'])
tag('runo/tags/blocks/immovable', ['minecraft:bedrock', 'minecraft:end_portal_frame', 'minecraft:end_portal', 'minecraft:end_gateway', 'minecraft:nether_portal', 'minecraft:barrier', 'minecraft:reinforced_deepslate', 'minecraft:budding_amethyst',
    'minecraft:moving_piston', 'minecraft:piston_head', opt('ae2:cable_bus')])
tag('runo/tags/blocks/not_copyable', ['#runo:immovable', 'minecraft:fire', 'minecraft:soul_fire', 'minecraft:frosted_ice', 'minecraft:spawner'])

# ---- advancements: also the chapters of the diary
def adv(name, icon, parent, crit, frame='task', hidden=False, toast=True):
    a = {'display': {'icon': {'item': icon}, 'title': {'translate': f'advancement.runo.{name}'}, 'description': {'translate': f'advancement.runo.{name}.desc'}, 'frame': frame, 'show_toast': toast, 'announce_to_chat': frame == 'challenge', 'hidden': hidden}, 'criteria': crit}
    if parent: a['parent'] = T + parent
    else: a['display']['background'] = T + 'textures/gui/advancements.png'
    if len(crit) > 1: a['requirements'] = [list(crit)]
    data(f'advancements/{name}', a)


def has(*items): return {f'has_{k}': {'trigger': 'minecraft:inventory_changed', 'conditions': {'items': [{'items': [x]}]}} for k, x in enumerate(items)}


CODE = {'done': {'trigger': 'minecraft:impossible'}}
adv('apprentice', T + PRIMER, None, has(T + PRIMER))
adv('root', T + 'telurite_shard', 'apprentice', has(T + 'telurite_shard'))
adv('book_awake', T + 'grimoire', 'root', CODE)
adv('listen', T + 'plumb', 'book_awake', has(T + 'plumb', T + 'stake'))
adv('first_rune', T + 'rune_plain', 'listen', has(*[T + p for p in PAGES if p.startswith('rune')]))
adv('first_draft', T + 'stake', 'first_rune', CODE)
adv('first_work', 'minecraft:iron_shovel', 'first_draft', CODE)
adv('nest', T + 'telurite_nest', 'first_rune', has(T + 'telurite_nest'))
adv('remembered', T + 'memory_plate', 'first_work', CODE)
adv('linked', T + 'link', 'first_work', CODE)
adv('monolith', T + 'monolith', 'linked', has(T + 'monolith'))
adv('delivered', T + 'telurite_block', 'monolith', CODE, 'goal')
adv('heart', T + 'heart_of_the_mountain', 'delivered', has(T + 'heart_of_the_mountain'), 'goal')
adv('plume', T + 'telurite_plume', 'heart', has(T + 'telurite_plume'), 'goal')
adv('debt_settled', T + 'rune_mountain', 'heart', CODE, 'challenge')
data('advancements/recipe_apprentice', {'criteria': has('minecraft:amethyst_shard'), 'rewards': {'recipes': [T + PRIMER]}})
data('advancements/recipes', {'criteria': has(T + 'telurite_shard'), 'rewards': {'recipes': [T + r[:-5] for r in sorted(os.listdir(os.path.join(R, 'data/runo/recipes')))]}})
print('ok')
