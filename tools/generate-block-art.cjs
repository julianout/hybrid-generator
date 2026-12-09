const fs = require('node:fs');
const path = require('node:path');
const zlib = require('node:zlib');

const artDirectory = path.resolve(__dirname, '../src/main/resources/assets/solar_chimney');
const textureDirectory = path.join(artDirectory, 'textures/block');
const itemDirectory = path.join(artDirectory, 'textures/item');
fs.mkdirSync(textureDirectory, { recursive: true });
fs.mkdirSync(itemDirectory, { recursive: true });

function crc32(bytes) {
    let crc = 0xffffffff;
    for (const byte of bytes) {
        crc ^= byte;
        for (let bit = 0; bit < 8; bit++) {
            crc = (crc >>> 1) ^ ((crc & 1) ? 0xedb88320 : 0);
        }
    }
    return (crc ^ 0xffffffff) >>> 0;
}

function pngChunk(name, data) {
    const body = Buffer.concat([Buffer.from(name, 'ascii'), data]);
    const length = Buffer.alloc(4);
    const crc = Buffer.alloc(4);
    length.writeUInt32BE(data.length);
    crc.writeUInt32BE(crc32(body));
    return Buffer.concat([length, body, crc]);
}

function writeTexture(name, painter, frames = 1, directory = textureDirectory) {
    const size = 16;
    const stride = 1 + size * 4;
    const height = size * frames;
    const pixels = Buffer.alloc(stride * height);
    for (let y = 0; y < height; y++) {
        for (let x = 0; x < size; x++) {
            painter(x, y % size, Math.floor(y / size)).copy(pixels, y * stride + 1 + x * 4);
        }
    }

    const header = Buffer.alloc(13);
    header.writeUInt32BE(size, 0);
    header.writeUInt32BE(height, 4);
    header[8] = 8;
    header[9] = 6; // RGBA
    const file = Buffer.concat([
        Buffer.from('89504e470d0a1a0a', 'hex'),
        pngChunk('IHDR', header),
        pngChunk('IDAT', zlib.deflateSync(pixels, { level: 9 })),
        pngChunk('IEND', Buffer.alloc(0)),
    ]);
    fs.writeFileSync(path.join(directory, `${name}.png`), file);
}

function pixel(color, alpha = 255) {
    return Buffer.from([...Buffer.from(color, 'hex'), alpha]);
}

function grain(x, y, seed, amplitude) {
    const hash = Math.imul(x + 13, 374761393) + Math.imul(y + seed, 668265263);
    return ((Math.imul(hash ^ (hash >>> 13), 1274126177) >>> 0) % (amplitude * 2 + 1)) - amplitude;
}

function shade(color, delta) {
    return Buffer.from([...Buffer.from(color, 'hex')].map(channel => Math.max(0, Math.min(255, channel + delta))).concat(255));
}

function isRivet(x, y) {
    return (x === 3 || x === 12) && (y === 3 || y === 12);
}

function plate(x, y, colors, seed) {
    if (x === 0 || y === 0) return pixel(colors.highlight);
    if (x === 15 || y === 15) return pixel(colors.shadow);
    if (x === 1 || y === 1 || x === 14 || y === 14) return pixel(colors.groove);
    if (isRivet(x, y)) return pixel(colors.rivet);
    if (isRivet(x - 1, y - 1)) return pixel(colors.shadow);
    return shade(colors.base, grain(x, y, seed, 5) + (y < 8 ? 3 : -2));
}

writeTexture('cast_iron', (x, y) => plate(x, y, {
    highlight: '656d72', shadow: '21292f', groove: '303a40', rivet: '879296', base: '414e54',
}, 59));
writeTexture('copper', (x, y) => plate(x, y, {
    highlight: 'f1b176', shadow: '714231', groove: 'a5694a', rivet: 'ffe0a2', base: 'c38659',
}, 37));
writeTexture('patina', (x, y) => plate(x, y, {
    highlight: '8cc6b3', shadow: '284740', groove: '426b62', rivet: 'deb17f', base: '5c9083',
}, 11));

writeTexture('window', (x, y) => {
    if (x === 0 || x === 15 || y === 0 || y === 15) return pixel('93c9c4', 100);
    const reflection = (x === 2 && y >= 2 && y <= 8) || (x === 3 && y >= 2 && y <= 5);
    return reflection ? pixel('c3e6dd', 95) : pixel('6ea29b', 25);
});

writeTexture('canopy_glass', (x, y) => {
    if (x === 0 || x === 15 || y === 0 || y === 15) return pixel('8bceb4', 180);
    if (x + y === 7 && x >= 2 && x <= 6) return pixel('dcf5ce', 130);
    if (x + y === 18 && x >= 4 && x <= 11) return pixel('a3dfc5', 95);
    return pixel('639e92', 47);
});

writeTexture('rotor', (x, y) => {
    const dx = x - 7.5;
    const dy = y - 7.5;
    const radius = Math.hypot(dx, dy);
    if (radius > 7.75) return pixel('000000', 0);
    if (radius > 6.85) return pixel(dx + dy < 0 ? 'c28a61' : '5c493e');
    if (radius < 1.65) return pixel(dx + dy < 0 ? 'ffe0a2' : 'b77043');
    if (radius < 2.45) return pixel('674333');
    const angle = Math.atan2(dy, dx) / (Math.PI * 2) + 1;
    const turn = angle * 6 + radius * 0.19;
    const blade = turn - Math.floor(turn);
    if (blade < 0.18) return pixel('ffcb87');
    if (blade < 0.53) return shade('cc8959', grain(x, y, 23, 10));
    if (blade < 0.69) return pixel('8b543e');
    return pixel('000000', 0);
});

writeTexture('grille', (x, y) => {
    if (x === 0 || y === 0 || x === 15 || y === 15) {
        return pixel(x + y < 15 ? '879995' : '283733');
    }
    if (x < 3 || x > 12) return pixel(y === 3 || y === 12 ? 'ddb180' : '45635a');
    if (y % 4 === 1) return pixel('85a59a');
    if (y % 4 === 2) return pixel('465b56');
    return pixel('222d2c');
});

function indicator(x, y, active, frame) {
    if (y < 3 || y > 12 || x < 2 || x > 13) return pixel('303938');
    if ((x - 3) % 4 > 1 || x === 2 || x === 13) return pixel('262323');
    if (!active) return pixel('674736');
    const pulse = 3 + frame * 4;
    return pixel(Math.abs(x - pulse) <= 1 ? 'fff2b1' : y <= 6 ? 'ffc46c' : 'c96c39');
}

writeTexture('indicator_idle', (x, y) => indicator(x, y, false, 0));
writeTexture('indicator_active', (x, y, frame) => indicator(x, y, true, frame), 3);
fs.writeFileSync(path.join(textureDirectory, 'indicator_active.png.mcmeta'), JSON.stringify({ animation: { frametime: 5 } }, null, 2) + '\n');

writeTexture('shaft_wall', (x, y) => {
    if (x === 0 || x === 15) return pixel(x === 0 ? '7d908e' : '344440');
    if (y === 2 || y === 13) return pixel('c68d64');
    if (y === 3 || y === 12) return pixel('694938');
    if (x < 3 || x > 12) return pixel('577469');
    return shade('495452', grain(x, y, 71, 6));
});

const upgradedShafts = [
    { tier: 2, rail: 'copper', brace: 'iron', core: 'cast_iron', trim: 'copper',
        metal: '716057', edge: 'b98b66', accent: 'efb271', recessed: '4a3e3a' },
    { tier: 3, rail: 'patina', brace: 'copper', core: 'patina', trim: 'patina',
        metal: '53786c', edge: '96c0a3', accent: 'd0e6aa', recessed: '324f46' },
    { tier: 4, rail: 'ceramic', brace: 'patina', core: 'ceramic', trim: 'ceramic',
        metal: '637d88', edge: 'a7cdd2', accent: 'bbf4ee', recessed: '374955' },
];

writeTexture('ceramic', (x, y) => plate(x, y, {
    highlight: 'd2e8e4', shadow: '436974', groove: '789da3', rivet: 'ddb893', base: 'a7c3c4',
}, 43));

for (const stage of upgradedShafts) {
    writeTexture(`shaft_wall_t${stage.tier}`, (x, y) => {
        if (x === 0 || y === 0) return pixel(stage.edge);
        if (x === 15 || y === 15) return pixel(stage.recessed);
        if ((x === 4 || x === 11) && y >= 4 && y <= 11) return pixel(stage.recessed);
        if (x === 5 || x === 10) return pixel(y === 4 || y === 11 ? stage.accent : stage.edge);
        if (y === 2 || y === 13) return pixel(stage.accent);
        return shade(stage.metal, grain(x, y, stage.tier, 6));
    });
}

function socket(x, y, energized, frame) {
    if (x < 2 || x > 13 || y < 2 || y > 13) {
        return shade('a76342', grain(x, y, 43, 7));
    }
    if (x < 4 || x > 11 || y < 4 || y > 11) return pixel('504346');
    if (x < 5 || x > 10 || y < 6 || y > 9) return pixel('2c252c');
    if (!energized) return pixel(y === 6 || y === 9 ? '984b28' : '603325');
    const glint = (x - 5 + frame) % 4 === 0;
    return pixel(glint ? 'ffe089' : y === 6 || y === 9 ? 'ffb755' : 'ec863d');
}

writeTexture('socket_idle', (x, y) => socket(x, y, false, 0));
writeTexture('socket_active', (x, y, frame) => socket(x, y, true, frame), 4);
fs.writeFileSync(path.join(textureDirectory, 'socket_active.png.mcmeta'), JSON.stringify({ animation: { frametime: 4 } }, null, 2) + '\n');

function blockTexture(name) {
    return `solar_chimney:block/${name}`;
}

const directions = ['down', 'up', 'north', 'south', 'west', 'east'];
function element(from, to, textureName, faces = directions) {
    return {
        from, to,
        faces: Object.fromEntries(faces.map(face => [face, { uv: [0, 0, 16, 16], texture: `#${textureName}` }])),
    };
}

function model(core, elements) {
    return {
        parent: 'minecraft:block/block',
        render_type: 'minecraft:translucent',
        ambientocclusion: false,
        textures: {
            particle: blockTexture(core),
            iron: blockTexture('cast_iron'),
            copper: blockTexture('copper'),
            patina: blockTexture('patina'),
            window: blockTexture('window'),
            canopy: blockTexture('canopy_glass'),
            rotor: blockTexture('rotor'),
            grille: blockTexture('grille'),
            shaft_wall: blockTexture('shaft_wall'),
            ceramic: blockTexture('ceramic'),
        },
        elements,
    };
}

function posts(bottom, top, size, texture) {
    return [[0, 0], [16 - size, 0], [0, 16 - size], [16 - size, 16 - size]].map(([x, z]) =>
        element([x, bottom, z], [x + size, top, z + size], texture));
}

function collar(bottom, top, width, texture) {
    return [
        element([0, bottom, 0], [16, top, width], texture),
        element([0, bottom, 16 - width], [16, top, 16], texture),
        element([0, bottom, width], [width, top, 16 - width], texture),
        element([16 - width, bottom, width], [16, top, 16 - width], texture),
    ];
}

function windows(bottom, top, edge, inset) {
    return [
        element([edge, bottom, inset], [16 - edge, top, inset + 0.125], 'window', ['north', 'south']),
        element([edge, bottom, 16 - inset - 0.125], [16 - edge, top, 16 - inset], 'window', ['south', 'north']),
        element([inset, bottom, edge], [inset + 0.125, top, 16 - edge], 'window', ['west', 'east']),
        element([16 - inset - 0.125, bottom, edge], [16 - inset, top, 16 - edge], 'window', ['east', 'west']),
    ];
}

function shaftSides() {
    const panels = [];
    for (const [start, end] of [[3.25, 5.1], [10.9, 12.75]]) {
        panels.push(
            element([start, 1.75, 0.4], [end, 14.25, 1.35], 'shaft_wall'),
            element([start, 1.75, 14.65], [end, 14.25, 15.6], 'shaft_wall'),
            element([0.4, 1.75, start], [1.35, 14.25, end], 'shaft_wall'),
            element([14.65, 1.75, start], [15.6, 14.25, end], 'shaft_wall'),
        );
    }
    return panels;
}

function rotorMount(east) {
    const side = (inner, outer, bottom, top, front, back, texture) => east
        ? element([16 - inner, bottom, front], [16 - outer, top, back], texture)
        : element([outer, bottom, front], [inner, top, back], texture);
    return [
        side(3.2, 1.8, 3.7, 13.35, 3.2, 12.8, 'iron'),
        side(1.8, 1.15, 4.1, 12.9, 3.65, 12.35, 'copper'),
        side(1.15, 0.85, 4.65, 12.35, 4.15, 11.85, 'grille'),
    ];
}

const turbine = model('cast_iron', [
    element([0, 0, 0], [16, 2, 16], 'iron'),
    ...collar(2, 3.5, 2, 'copper'),
    ...posts(3.5, 14, 1.75, 'iron'),
    ...collar(14, 15, 2, 'patina'),
    ...collar(15, 16, 2, 'copper'),
    element([2, 3.5, 2.5], [14, 13.5, 3.5], 'iron'),
    element([3, 4, 1.6], [13, 12.15, 2.5], 'grille'),
    element([3, 12.4, 1], [13, 13.65, 2.7], 'indicator', ['north']),
    element([3, 4, 13], [13, 13.5, 15], 'grille'),
    ...rotorMount(false),
    ...rotorMount(true),
    element([0.5, 12.95, 3.5], [1.8, 13.95, 12.5], 'indicator', ['west']),
    element([14.2, 12.95, 3.5], [15.5, 13.95, 12.5], 'indicator', ['east']),
    element([5, 1.6, -0.5], [11, 4.25, 0.75], 'socket'),
]);
Object.assign(turbine.textures, {
    socket: blockTexture('socket_idle'),
    indicator: blockTexture('indicator_idle'),
});
const turbineItem = {
    parent: blockTexture('turbine_casing'),
    render_type: 'minecraft:translucent',
    elements: [
        ...turbine.elements,
        element([0.8, 3.3, 2.8], [1.2, 13.7, 13.2], 'rotor', ['west']),
        element([14.8, 3.3, 2.8], [15.2, 13.7, 13.2], 'rotor', ['east']),
    ],
};

const shaft = model('cast_iron', [
    ...collar(0, 0.75, 1.75, 'iron'),
    ...collar(0.75, 1.75, 1.75, 'copper'),
    ...posts(1.75, 14.25, 3.25, 'iron'),
    ...shaftSides(),
    ...windows(1.75, 14.25, 5.1, 1.15),
    ...collar(14.25, 15.25, 1.75, 'copper'),
    ...collar(15.25, 16, 1.75, 'iron'),
]);

function upgradedShaft(stage) {
    const bands = stage.tier === 2 ? [[7.5, 8.5]]
        : stage.tier === 3 ? [[4, 4.75], [11.25, 12]]
        : [[3.5, 4], [7, 9], [12, 12.5]];
    const shell = model(stage.core, [
        ...collar(0, 0.75, 2, 'iron'),
        ...collar(0.75, 1.75, 2.25, stage.rail),
        ...posts(1.75, 14.25, 3.25, stage.trim),
        ...shaftSides(),
        ...windows(1.75, 14.25, 5.1, 1.15),
        ...bands.flatMap(([bottom, top]) => collar(bottom, top, 1.05, stage.brace)),
        ...collar(14.25, 15.25, 2.25, stage.rail),
        ...collar(15.25, 16, 2, 'iron'),
    ]);
    shell.textures.shaft_wall = blockTexture(`shaft_wall_t${stage.tier}`);
    return shell;
}

const collector = model('patina', [
    ...collar(14, 15, 0.9, 'iron'),
    ...collar(15, 16, 0.9, 'patina'),
    element([0.9, 15.55, 0.9], [15.1, 15.7, 15.1], 'canopy', ['down', 'up']),
    element([7.7, 15, 0.9], [8.3, 15.85, 15.1], 'patina'),
    ...posts(14, 15.3, 1.65, 'copper'),
]);

function writeJson(file, contents) {
    const destination = path.join(artDirectory, file);
    fs.mkdirSync(path.dirname(destination), { recursive: true });
    fs.writeFileSync(destination, JSON.stringify(contents, null, 2) + '\n');
}

function writeFuelSprite(name, palette, rows) {
    writeTexture(name, (x, y) => {
        const shade = palette[rows[y]?.[x]];
        return shade ? pixel(shade) : pixel('000000', 0);
    }, 1, itemDirectory);
    writeJson(`models/item/${name}.json`, {
        parent: 'minecraft:item/generated',
        textures: { layer0: `solar_chimney:item/${name}` },
    });
}

writeFuelSprite('coal_briquette', { o: '26272a', s: '343437', m: '51504d', h: '76716a', c: '9a8b73' }, [
    '',
    '',
    '      oooo',
    '    oohhhhhoo',
    '   ohhcmmmhho',
    '  ohmhmmhmsmo',
    '  ommmmmsmmso',
    '  ossmsmssmso',
    '  omsmsmsmsoo',
    '  osmsssssmso',
    '  ossmsssmsso',
    '   osmmsssso',
    '    ooossso',
    '       ooo',
]);

writeFuelSprite('metallurgical_coke', { o: '202528', s: '303a3e', m: '505e60', h: '80908d', c: 'a3a99a' }, [
    '',
    '       oo',
    '      ohcooo',
    '     ohhmhho',
    '    ohmsmmmooo',
    '    ommmmshhho',
    '    osssommhso',
    '  ooommsmsssmo',
    '  ohhhmssmssso',
    ' ohmcmmomsmsso',
    ' ommsmmossooo',
    ' ommsmsoo',
    '  osmsso',
    '   oooo',
]);

writeFuelSprite('dense_carbon', { o: '202b30', s: '33434b', m: '586b75', h: '899ca4', c: 'beded8' }, [
    '',
    '       oooo',
    '     oochhhoo',
    '   ooohmmmmhho',
    '  occhmmmhmmmo',
    '  ohhmmhmmmmoo',
    '  ohmmmmmmmmsso',
    '  ohmmmmsmmmso',
    '  ohmmmsmmmsoo',
    '  osmmsmmmssso',
    '  ossmmmmssso',
    '   osmmmmsoo',
    '    oossooo',
    '      ooo',
]);

writeJson('models/block/turbine_casing.json', turbine);
writeJson('models/block/turbine.json', {
    parent: blockTexture('turbine_casing'),
    render_type: 'minecraft:translucent',
});
writeJson('models/block/turbine_active.json', {
    parent: blockTexture('turbine_casing'),
    render_type: 'minecraft:translucent',
    textures: {
        socket: blockTexture('socket_active'),
        indicator: blockTexture('indicator_active'),
    },
});
writeJson('models/block/shaft.json', shaft);
writeJson('models/block/collector.json', collector);

writeJson('models/item/turbine.json', turbineItem);
const sections = ['shaft', 'collector'];
for (const stage of upgradedShafts) {
    const id = `shaft_t${stage.tier}`;
    writeJson(`models/block/${id}.json`, upgradedShaft(stage));
    sections.push(id);
}
for (const block of sections) {
    writeJson(`models/item/${block}.json`, { parent: blockTexture(block) });
}

const turbineStates = {};
for (const [direction, rotation] of Object.entries({ north: 0, east: 90, south: 180, west: 270 })) {
    for (const active of [false, true]) {
        turbineStates[`active=${active},facing=${direction}`] = {
            model: blockTexture(active ? 'turbine_active' : 'turbine'),
            ...(rotation === 0 ? {} : { y: rotation }),
        };
    }
}
writeJson('blockstates/turbine.json', { variants: turbineStates });
for (const block of sections) {
    writeJson(`blockstates/${block}.json`, { variants: { '': { model: blockTexture(block) } } });
}

writeTexture('reflected_light', x => {
    const distance = Math.abs(x - 7.5) / 7.5;
    return pixel('ffffff', Math.round(255 * Math.pow(1 - distance, 2)));
});
writeTexture('silver_reflector', (x, y) => {
    const diagonal = x + Math.floor(y / 2);
    if (diagonal >= 7 && diagonal <= 9) return shade('e6f4f4', -Math.floor(y / 3));
    if (diagonal === 12) return pixel('cee4e9');
    return shade('a7c8d5', Math.floor((15 - y) / 4) * 5 - Math.floor(x / 4) * 2);
});
writeTexture('beam_steel', (x, y) => {
    if (x === 0) return pixel('65767b');
    if (x === 15) return pixel('28353d');
    return shade('415057', grain(x, y, 23, 3));
});
writeTexture('bolted_steel', (x, y) => plate(x, y, {
    highlight: 'abb9b8', shadow: '354046', groove: '657377', rivet: 'd2d7cd', base: '828f90',
}, 33));
writeTexture('receiver_aperture', (x, y) => {
    if (x === 0 || x === 15 || y < 2 || y > 13) return pixel('573e33');
    if (x === 5 || x === 10) return pixel('865231');
    if (y >= 7 && y <= 9) return pixel('ffdd91');
    return pixel(y >= 4 && y <= 11 ? 'e6a453' : 'bd773d');
});

const porticoTextures = {
    beam: blockTexture('beam_steel'),
    steel: blockTexture('bolted_steel'),
    iron: blockTexture('cast_iron'),
    mirror: blockTexture('silver_reflector'),
    aperture: blockTexture('receiver_aperture'),
};

const gantry = [
    element([4, 0, 4], [12, 1.5, 12], 'steel'),
    element([5, 1.5, 5], [11, 14.5, 6.25], 'beam'),
    element([5, 1.5, 9.75], [11, 14.5, 11], 'beam'),
    element([7, 1.5, 6.25], [9, 14.5, 9.75], 'beam'),
    element([4, 14.5, 4], [12, 16, 12], 'steel'),
];

const heliostat = [
    element([0, 0, 5.75], [16, 1, 10.25], 'beam'),
    element([0, 1, 7.25], [16, 2.5, 8.75], 'beam'),
    element([0, 2.5, 5.75], [16, 3.25, 10.25], 'steel'),
    element([6.75, 1.1, 0], [9.25, 2.4, 16], 'beam'),
    element([2.5, 3.25, 6.75], [4, 7.8, 9.25], 'beam'),
    element([12, 3.25, 6.75], [13.5, 7.8, 9.25], 'beam'),
    element([1.5, 6.25, 6.75], [14.5, 8.25, 9.25], 'steel'),
];
function tiltedMirrorPart(part) {
    return { ...part, rotation: { origin: [8, 8, 8], axis: 'x', angle: -22.5 } };
}
heliostat.push(tiltedMirrorPart(element([0.25, 8.25, 0.25], [15.75, 8.875, 15.75], 'steel')));
for (const x of [0.65, 8.15]) {
    const tile = element([x, 8.875, 0.7], [x + 7.2, 9.125, 15.3], 'steel');
    tile.faces.up = { uv: [0, 0, 16, 16], texture: '#mirror' };
    heliostat.push(tiltedMirrorPart(tile));
}
for (const x of [2.5, 12]) {
    heliostat.push(tiltedMirrorPart(element([x, 7.55, 1], [x + 1.5, 8.25, 15], 'beam')));
}

const receiver = [];
function chamferedHousing(bottom, top, inset, texture) {
    const end = 16 - inset;
    receiver.push(element([3, bottom, inset], [13, top, end], texture));
    receiver.push(element([inset, bottom, 3], [3, top, 13], texture));
    receiver.push(element([13, bottom, 3], [end, top, 13], texture));
}
chamferedHousing(0, 2.25, 0.5, 'steel');
chamferedHousing(2.25, 13.75, 1, 'iron');
chamferedHousing(13.75, 16, 0.5, 'steel');
for (const face of ['north', 'south', 'west', 'east']) {
    const negative = face === 'north' || face === 'west';
    const front = negative ? 0.25 : 15;
    const lens = negative ? 0.125 : 15.75;
    const widthAlongX = face === 'north' || face === 'south';
    function panel(left, right, bottom, top, depth, thickness, texture) {
        return widthAlongX
            ? element([left, bottom, depth], [right, top, depth + thickness], texture)
            : element([depth, bottom, left], [depth + thickness, top, right], texture);
    }
    receiver.push(panel(3.1, 12.9, 4, 12, front, 0.75, 'beam'));
    receiver.push({ ...panel(4, 12, 5.5, 10.5, lens, 0.125, 'aperture'), shade: false });
}

for (const [id, elements] of Object.entries({ gantry, heliostat, receiver })) {
    writeJson(`models/block/${id}.json`, {
        parent: 'minecraft:block/block',
        textures: { particle: id === 'heliostat' ? porticoTextures.mirror : porticoTextures.beam, ...porticoTextures },
        elements,
    });
    writeJson(`models/item/${id}.json`, { parent: blockTexture(id) });
    const variants = {};
    if (id === 'heliostat') {
        for (const [facing, y] of Object.entries({ north: 0, east: 90, south: 180, west: 270 })) {
            variants[`facing=${facing}`] = { model: blockTexture(id), y };
        }
    } else {
        variants[''] = { model: blockTexture(id) };
    }
    writeJson(`blockstates/${id}.json`, { variants });
}

function housingPlate(x, y, seed, copper) {
    if (y === 0 || y === 15) return pixel(y === 0 ? 'c1cac6' : '343e43');
    if (y === 2 || y === 13) return pixel(copper ? (y === 2 ? 'b98258' : '724831') : '819397');
    if (x === 0 || x === 15 || y === 3 || y === 12) return pixel('344149');
    if (isRivet(x, y) || ((x === 3 || x === 12) && y === 11)) return pixel('a8b7b7');
    return shade(y < 8 ? '626f73' : '4d5b62', grain(x, y, seed, 4));
}

writeTexture('housing_footing', (x, y) => housingPlate(x, y, 52, true));
writeTexture('housing_plating', (x, y) => {
    if (x >= 5 && x <= 10 && y >= 5 && y <= 10) {
        return pixel(y % 2 === 1 ? '718285' : '3f4f56');
    }
    return housingPlate(x, y, 73, false);
});
function lens(x, y) {
    return x >= 3 && x <= 12 && y >= 6 && y <= 9 && x !== 6 && x !== 9;
}

writeTexture('housing_aperture', (x, y) => {
    if (lens(x, y)) return pixel(y === 7 ? 'ffbb75' : y === 8 ? 'bc733a' : '945731');
    if (x >= 2 && x <= 13 && y >= 5 && y <= 10) return pixel('332a29');
    return housingPlate(x, y, 29, false);
});
writeTexture('housing_lens_glow', (x, y) => lens(x, y) ? pixel('ffffff', y === 7 ? 255 : 155) : pixel('000000', 0));
writeTexture('housing_column', (x, y) => {
    if (x >= 4 && x <= 11 && y >= 4 && y <= 11) {
        if (x === 4 || x === 11 || y === 4 || y === 11) return pixel('769493');
        if (x === 5 && y < 8) return pixel('9bb8ae');
        return pixel('374E52');
    }
    return housingPlate(x, y, 62, true);
});
writeTexture('housing_column_glow', (x, y) =>
    x >= 4 && x <= 11 && y === 11 ? pixel('ffffff', 238) : pixel('000000', 0));

const casing = [
    ...collar(0, 2, 2, 'beam'),
    ...posts(2, 14, 2, 'beam'),
    ...collar(14, 16, 2, 'steel'),
    element([2, 7, 0.75], [14, 8, 1.75], 'beam'),
    element([2, 7, 14.25], [14, 8, 15.25], 'beam'),
    element([0.75, 7, 2], [1.75, 8, 14], 'beam'),
    element([14.25, 7, 2], [15.25, 8, 14], 'beam'),
];
const hatch = [
    element([0, 0, 0.65], [16, 16, 15], 'footing'),
    element([1.5, 2.4, 0.15], [14.5, 13.6, 0.65], 'plate'),
    element([3.5, 5.1, 0], [12.5, 11.4, 0.15], 'socket'),
];
for (const [id, elements] of [['concentrator_casing', casing], ['service_hatch', hatch]]) {
    writeJson(`models/block/${id}.json`, {
        parent: 'minecraft:block/block',
        textures: {
            particle: porticoTextures.beam, ...porticoTextures,
            footing: blockTexture('housing_footing'),
            plate: blockTexture('housing_plating'),
            socket: blockTexture('socket_idle'),
        },
        elements,
    });
    writeJson(`models/item/${id}.json`, { parent: blockTexture(id) });
    const variants = {};
    for (const [facing, y] of Object.entries({ north: 0, east: 90, south: 180, west: 270 })) {
        if (id === 'service_hatch') variants[`facing=${facing}`] = { model: blockTexture(id), y };
    }
    if (id === 'concentrator_casing') variants['part=frame'] = { model: blockTexture(id) };
    writeJson(`blockstates/${id}.json`, { variants });
}

const shellTextures = {
    particle: porticoTextures.beam, ...porticoTextures,
    footing: blockTexture('housing_footing'),
    plating: blockTexture('housing_plating'),
    collector: blockTexture('housing_aperture'),
    column: blockTexture('housing_column'),
    copper: blockTexture('copper'),
    brass: blockTexture('rotor'),
    dark: blockTexture('receiver_recess'),
};

writeTexture('receiver_recess', (x, y) => shade(y % 4 === 1 ? '3c5056' : '202b30', grain(x, y, 21, 3)));

function roofCap() {
    return element([0, 15, 0], [16, 16.35, 16], 'steel', ['up']);
}

function shellCorner(texture) {
    return [
        element([1.5, 0, -0.45], [16, 16, 2.45], texture),
        element([-0.45, 0, 1.5], [1.5, 16, 16], texture),
        element([-0.75, 0, -0.75], [1.5, 16, 1.5], 'beam'),
        element([-0.85, 0, -0.85], [1.6, 1.35, 1.6], 'steel'),
        element([-0.85, 14.65, -0.85], [1.6, 16, 1.6], 'steel'),
        roofCap(),
    ];
}

function solidFace(texture) {
    return [
        element([0, 0, -0.45], [16, 16, 2], texture),
        roofCap(),
    ];
}

const shellGrille = [
    element([0, 0, 3.625], [16, 16, 4.375], 'dark'),
    element([0, 0, -0.45], [2, 16, 3.625], 'footing'),
    element([14, 0, -0.45], [16, 16, 3.625], 'footing'),
    element([2, 0, -0.45], [14, 2.1, 3.625], 'footing'),
    element([2, 13.9, -0.45], [14, 16, 3.625], 'footing'),
    element([2, 2.1, -0.52], [3.3, 13.9, 0.75], 'beam'),
    element([12.7, 2.1, -0.52], [14, 13.9, 0.75], 'beam'),
    roofCap(),
];

const shellRotor = [
    element([6.7, 6.7, 6.75], [9.3, 9.3, 9.15], 'steel'),
];
for (let sector = 0; sector < 4; sector++) {
    for (const [left, bottom, right, top] of [[7.3, 8.8, 9.85, 12.35], [8.35, 12.35, 10.1, 13.1]]) {
        const bounds = [[left - 8, bottom - 8], [right - 8, top - 8]];
        for (let quarter = 0; quarter < sector; quarter++) {
            for (const point of bounds) [point[0], point[1]] = [-point[1], point[0]];
        }
        shellRotor.push(element(
            [8 + Math.min(bounds[0][0], bounds[1][0]), 8 + Math.min(bounds[0][1], bounds[1][1]), 7.45],
            [8 + Math.max(bounds[0][0], bounds[1][0]), 8 + Math.max(bounds[0][1], bounds[1][1]), 8.6],
            'brass',
        ));
    }
}

const housingVariants = { 'part=frame': { model: blockTexture('concentrator_casing') } };
for (const [name, elements] of Object.entries({
    base_corner: shellCorner('footing'),
    corner: shellCorner('plating'),
    footing: solidFace('footing'),
    grille: shellGrille,
    aperture: solidFace('collector'),
    column: solidFace('column'),
    rotor: shellRotor,
})) {
    const id = `concentrator_${name}`;
    writeJson(`models/block/${id}.json`, { parent: 'minecraft:block/block', textures: shellTextures, elements });
    housingVariants[`part=${name}`] = { model: blockTexture(id) };
}
writeJson('blockstates/concentrator_casing.json', { variants: housingVariants });
