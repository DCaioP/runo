#!/usr/bin/env python3
"""Writes the JSON the game reads (models, recipes, loot, tags, advancements, sounds). Run it after changing something here."""
import json, os, shutil
R = os.path.join(os.path.dirname(os.path.abspath(__file__)), '..', 'src', 'generated', 'resources')
shutil.rmtree(R, ignore_errors=True)
T = 'telurica:'


def put(path, obj):
    p = os.path.join(R, path + '.json')
    os.makedirs(os.path.dirname(p), exist_ok=True)
    with open(p, 'w', encoding='utf-8') as f:
        json.dump(obj, f, ensure_ascii=False, indent=2)
        f.write('\n')


def asset(path, obj): put('assets/telurica/' + path, obj)
def data(path, obj): put('data/telurica/' + path, obj)


PAGES = ['plumb', 'stake', 'rune_plain', 'rune_wind', 'rune_slope', 'rune_sprout', 'rune_well', 'rune_moss', 'memory_plate', 'link', 'rune_river', 'rune_mountain']
BOOKS = ['grimoire', 'grimoire_diamond', 'grimoire_netherite']
BUDS = ['small_telurite_bud', 'medium_telurite_bud', 'large_telurite_bud', 'telurite_cluster']

# ---- models
# What each page turns into in the hand while it is open: a tool of light.
HELD = {'plumb': 'plumb', 'stake': 'lantern', 'rune_plain': 'ruler', 'rune_wind': 'rake', 'rune_slope': 'wedge', 'rune_sprout': 'sprout', 'rune_well': 'pick', 'rune_moss': 'brush',
        'memory_plate': 'frame', 'link': 'chain', 'rune_river': 'oar', 'rune_mountain': 'horn'}
for i in PAGES + ['telurite_shard', 'heart_of_the_mountain']:
    m = {'parent': 'item/generated', 'textures': {'layer0': f'{T}item/{i}'}}
    if i in HELD: m['overrides'] = [{'predicate': {f'{T}light': 1}, 'model': f'{T}item/light/{HELD[i]}'}]
    asset(f'models/item/{i}', m)
for i in BOOKS:
    # Flat in menus, a real book everywhere else: the renderer picks.
    asset(f'models/item/{i}', {'parent': 'builtin/entity', 'gui_light': 'front', 'display': {
        'thirdperson_righthand': {'rotation': [0, 0, 0], 'translation': [0, 3, 1], 'scale': [.85, .85, .85]},
        'thirdperson_lefthand': {'rotation': [0, 0, 0], 'translation': [0, 3, 1], 'scale': [.85, .85, .85]},
        'firstperson_righthand': {'rotation': [0, -70, 12], 'translation': [1.5, 4, 1], 'scale': [.75, .75, .75]},
        'firstperson_lefthand': {'rotation': [0, -70, 12], 'translation': [1.5, 4, 1], 'scale': [.75, .75, .75]},
        'ground': {'translation': [0, 3, 0], 'scale': [.6, .6, .6]}, 'fixed': {'rotation': [0, 180, 0], 'scale': [1.1, 1.1, 1.1]}}})
    asset(f'models/item/{i}_flat', {'parent': 'item/generated', 'textures': {'layer0': f'{T}item/{i}'}})
LIGHT = ['ruler', 'rake', 'wedge', 'sprout', 'pick', 'brush', 'lantern', 'plumb', 'frame', 'chain', 'oar', 'horn']
for i in LIGHT:
    held = {'rotation': [0, -90, 18], 'translation': [0.6, 4.4, 0.2], 'scale': [.46, .46, .46]}
    asset(f'models/item/light/{i}', {'parent': 'item/handheld', 'textures': {'layer0': f'{T}item/light/{i}'}, 'display': {
        'firstperson_righthand': held, 'firstperson_lefthand': {**held, 'rotation': [0, 90, -18]}}})
for b in ['telurite_block', 'telurite_nest']:
    asset(f'models/block/{b}', {'parent': 'block/cube_all', 'textures': {'all': f'{T}block/{b}'}})
    asset(f'models/item/{b}', {'parent': f'{T}block/{b}'})
    asset(f'blockstates/{b}', {'variants': {'': [{'model': f'{T}block/{b}', 'y': y} for y in (0, 90, 180, 270)]}})
ROT = {'up': {}, 'down': {'x': 180}, 'north': {'x': 90}, 'south': {'x': 90, 'y': 180}, 'west': {'x': 90, 'y': 270}, 'east': {'x': 90, 'y': 90}}
for b in BUDS:
    asset(f'models/block/{b}', {'parent': 'block/cross', 'render_type': 'cutout', 'textures': {'cross': f'{T}block/{b}'}})
    asset(f'models/item/{b}', {'parent': 'item/generated', 'textures': {'layer0': f'{T}block/{b}'}})
    asset(f'blockstates/{b}', {'variants': {f'facing={d}': {'model': f'{T}block/{b}', **r} for d, r in ROT.items()}})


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


def ev(name, volume=1.0, pitch=1.0): return {'name': name, 'type': 'event', 'volume': volume, 'pitch': pitch}


S = {
    'grimoire.open': [ev('minecraft:item.book.page_turn', 1, .8), ev('minecraft:block.amethyst_block.chime', .6, .8)],
    'grimoire.close': [ev('minecraft:item.book.put', 1, 1)],
    'grimoire.float': [ev('minecraft:block.enchantment_table.use', .5, 1.5)],
    'grimoire.page': [ev('minecraft:item.book.page_turn', 1, 1.15)],
    'grimoire.awaken': [ev('minecraft:block.beacon.activate', 1, 1.4)],
    'grimoire.draw': [ev('minecraft:block.amethyst_block.hit', 1, 1.1)],
    'grimoire.stake': [ev('minecraft:block.wood.place', 1, 1.2)],
    'grimoire.copy': [ev('minecraft:block.respawn_anchor.charge', .7, 1.5)],
    'grimoire.link': [ev('minecraft:block.chain.place', 1, 1)],
    'grimoire.charge': [ev('minecraft:block.amethyst_cluster.break', .8, 1.3)],
    'work.start': [ev('minecraft:block.beacon.power_select', .8, 1.2)],
    'work.finish': [ev('minecraft:block.amethyst_block.resonate', 1, 1)],
    'work.fail': [ev('minecraft:block.beacon.deactivate', .8, 1.2)],
    'work.cut': [ev('minecraft:block.rooted_dirt.break', .8, .8)],
    'work.land': [ev('minecraft:block.packed_mud.place', .9, .8)],
    'work.lift': [ev('minecraft:entity.warden.emerge', .25, 1.6)],
    'work.let_down': [ev('minecraft:entity.iron_golem.step', 1, .5)],
    'monolith.hum': [ev('minecraft:block.beacon.ambient', .8, .7)],
    'geode.hum': [ev('minecraft:block.amethyst_block.resonate', .5, .7)],
    'story.debt_settled': [ev('minecraft:ui.toast.challenge_complete', 1, .9)],
}
asset('sounds', {k: {'subtitle': 'subtitles.telurica.' + k, 'sounds': v} for k, v in S.items()})

# ---- recipes
FORGE = {'copper': {'tag': 'forge:ingots/copper'}, 'steel': None}


def shaped(name, rows, keys, out=None, n=1, kind='minecraft:crafting_shaped'):
    data(f'recipes/{name}', {'type': kind, 'category': 'misc', 'pattern': rows, 'key': keys, 'result': {'item': out or T + name, 'count': n}})


def i(n): return {'item': n if ':' in n else 'minecraft:' + n}
def t(n): return {'tag': n}


SH = i(T + 'telurite_shard')
CU = t('forge:ingots/copper')
data('recipes/grimoire', {'type': 'minecraft:crafting_shapeless', 'category': 'misc', 'ingredients': [i('book'), SH], 'result': {'item': T + 'grimoire'}})
shaped('grimoire_diamond', ['SDS', 'DGD', 'SDS'], {'S': SH, 'D': t('forge:gems/diamond'), 'G': i(T + 'grimoire')}, kind=T + 'cover')
shaped('grimoire_netherite', ['SSS', 'SGS', 'SNS'], {'S': SH, 'N': t('forge:ingots/netherite'), 'G': i(T + 'grimoire_diamond')}, kind=T + 'cover')
shaped('plumb', [' L ', 'CSC'], {'L': t('forge:string'), 'C': CU, 'S': SH})
shaped('stake', ['SW', '/ ', '/ '], {'S': SH, 'W': i('red_wool'), '/': t('forge:rods/wooden')})
THEME = {'plain': i('smooth_stone_slab'), 'wind': t('forge:feathers'), 'slope': i('stone_stairs'), 'sprout': t('minecraft:saplings'), 'well': i('bucket'), 'moss': i('moss_block'), 'river': i('clay_ball'), 'mountain': t('forge:cobblestone/deepslate')}
for k, v in THEME.items():
    late = k in ('river', 'mountain')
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

# ---- tags
def tag(path, values): put(f'data/{path}', {'replace': False, 'values': values})
def opt(x): return {'id': x, 'required': False}


tag('minecraft/tags/blocks/mineable/pickaxe', [T + b for b in ['telurite_block', 'telurite_nest', 'monolith'] + BUDS])
tag('minecraft/tags/blocks/needs_stone_tool', [T + 'monolith'])
tag('ae2/tags/blocks/growth_acceleratable', [T + 'telurite_nest'])
tag('create/tags/blocks/movable_empty_collider', [])
tag('curios/tags/items/charm', [T + b for b in BOOKS])
tag('minecraft/tags/items/bookshelf_books', [T + b for b in BOOKS])
tag('forge/tags/items/gems/telurite', [T + 'telurite_shard'])
tag('forge/tags/items/gems', ['#forge:gems/telurite'])
tag('forge/tags/blocks/storage_blocks/telurite', [T + 'telurite_block'])
tag('forge/tags/items/storage_blocks/telurite', [T + 'telurite_block'])
tag('telurica/tags/items/grimoires', [T + b for b in BOOKS])
tag('telurica/tags/items/runes', [T + b for b in PAGES if b.startswith('rune')])
tag('telurica/tags/blocks/growth', ['#minecraft:leaves', '#minecraft:logs', '#minecraft:saplings', '#minecraft:flowers', '#minecraft:crops', '#minecraft:cave_vines', 'minecraft:bamboo', 'minecraft:sugar_cane',
    'minecraft:cactus', 'minecraft:vine', 'minecraft:glow_lichen', 'minecraft:moss_carpet', 'minecraft:snow', 'minecraft:brown_mushroom_block', 'minecraft:red_mushroom_block', 'minecraft:mushroom_stem',
    'minecraft:pumpkin', 'minecraft:melon', 'minecraft:cocoa', 'minecraft:bee_nest', 'minecraft:big_dripleaf', 'minecraft:big_dripleaf_stem', 'minecraft:small_dripleaf', 'minecraft:mangrove_roots', 'minecraft:chorus_plant', 'minecraft:chorus_flower'])
tag('telurica/tags/blocks/topsoil', ['minecraft:grass_block', 'minecraft:podzol', 'minecraft:mycelium', 'minecraft:dirt_path', 'minecraft:farmland'])
tag('telurica/tags/blocks/natural', ['#telurica:topsoil', '#minecraft:dirt', '#minecraft:sand', '#minecraft:base_stone_overworld', '#minecraft:base_stone_nether', '#minecraft:terracotta', '#minecraft:nylium', '#forge:gravel', '#forge:sandstone', '#forge:ores',
    '#minecraft:snow', '#minecraft:ice', '#forge:cobblestone', '#forge:end_stones', 'minecraft:clay', 'minecraft:mud', 'minecraft:moss_block', 'minecraft:calcite', 'minecraft:dripstone_block', 'minecraft:smooth_basalt', 'minecraft:obsidian', 'minecraft:magma_block',
    'minecraft:soul_sand', 'minecraft:soul_soil', 'minecraft:sculk', 'minecraft:packed_mud', 'minecraft:amethyst_block', 'minecraft:powder_snow'])
tag('telurica/tags/blocks/filler', ['minecraft:dirt', 'minecraft:coarse_dirt', 'minecraft:cobblestone', 'minecraft:cobbled_deepslate', 'minecraft:stone', 'minecraft:deepslate', 'minecraft:andesite', 'minecraft:diorite', 'minecraft:granite', 'minecraft:tuff',
    'minecraft:netherrack', 'minecraft:blackstone', 'minecraft:basalt', 'minecraft:end_stone', 'minecraft:mud', 'minecraft:calcite'])
tag('telurica/tags/blocks/immovable', ['minecraft:bedrock', 'minecraft:end_portal_frame', 'minecraft:end_portal', 'minecraft:end_gateway', 'minecraft:nether_portal', 'minecraft:barrier', 'minecraft:reinforced_deepslate', 'minecraft:budding_amethyst',
    'minecraft:moving_piston', 'minecraft:piston_head', opt('ae2:cable_bus')])
tag('telurica/tags/blocks/not_copyable', ['#telurica:immovable', 'minecraft:fire', 'minecraft:soul_fire', 'minecraft:frosted_ice', 'minecraft:spawner'])

# ---- advancements: also the chapters of the diary
def adv(name, icon, parent, crit, frame='task', hidden=False, toast=True):
    a = {'display': {'icon': {'item': icon}, 'title': {'translate': f'advancement.telurica.{name}'}, 'description': {'translate': f'advancement.telurica.{name}.desc'}, 'frame': frame, 'show_toast': toast, 'announce_to_chat': frame == 'challenge', 'hidden': hidden}, 'criteria': crit}
    if parent: a['parent'] = T + parent
    else: a['display']['background'] = T + 'textures/gui/advancements.png'
    if len(crit) > 1: a['requirements'] = [list(crit)]
    data(f'advancements/{name}', a)


def has(*items): return {f'has_{k}': {'trigger': 'minecraft:inventory_changed', 'conditions': {'items': [{'items': [x]}]}} for k, x in enumerate(items)}


CODE = {'done': {'trigger': 'minecraft:impossible'}}
adv('root', T + 'telurite_shard', None, has(T + 'telurite_shard'))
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
adv('debt_settled', T + 'rune_mountain', 'heart', CODE, 'challenge')
data('advancements/recipes', {'criteria': has(T + 'telurite_shard'), 'rewards': {'recipes': [T + r[:-5] for r in sorted(os.listdir(os.path.join(R, 'data/telurica/recipes')))]}})
print('ok')
