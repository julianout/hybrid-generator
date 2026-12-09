const fs = require('node:fs');
const path = require('node:path');
const zlib = require('node:zlib');

const artDirectory = path.resolve(__dirname, '../src/main/resources/assets/solar_chimney');
const textureDirectory = path.join(artDirectory, 'textures/block');
fs.mkdirSync(textureDirectory, { recursive: true });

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

function writeTexture(name, painter, frames = 1) {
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
    fs.writeFileSync(path.join(textureDirectory, `${name}.png`), file);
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
    highlight: '555760', shadow: '242830', groove: '333741', rivet: '747681', base: '414550',
}, 59));
writeTexture('copper', (x, y) => plate(x, y, {
    highlight: 'bb7449', shadow: '643727', groove: '995234', rivet: 'dd955c', base: 'ac633f',
}, 37));
writeTexture('patina', (x, y) => plate(x, y, {
    highlight: '5b8779', shadow: '2a493d', groove: '3b6351', rivet: 'af7550', base: '4c7a69',
}, 11));

writeTexture('window', (x, y) => {
    if (x === 0 || x === 15 || y === 0 || y === 15) return pixel('a8bec2', 185);
    const reflection = ((x + y === 7) && x >= 2 && x <= 5) || ((x + y === 22) && x >= 10 && x <= 12);
    return reflection ? pixel('aec8cb', 90) : pixel('859ea3', 34);
});

writeTexture('canopy_glass', (x, y) => {
    if (x === 0 || x === 15 || y === 0 || y === 15) return pixel('b3cfb4', 222);
    const reflection = ((x + y === 8) && x >= 2 && x <= 6) || ((x + y === 11) && x >= 4 && x <= 6);
    return reflection ? pixel('dbebc7', 160) : pixel('9abad1', 62);
});

writeTexture('rotor', (x, y) => {
    const section = Math.floor((x + y) / 4) % 4;
    const tones = ['c9804b', 'd69556', 'a85433', '905239'];
    return shade(tones[section], grain(x, y, 23, 4));
});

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

const turbine = model('cast_iron', [
    element([0, 0, 0], [16, 2, 16], 'iron'),
    ...collar(2, 3, 2, 'copper'),
    ...posts(3, 14, 2, 'iron'),
    ...windows(3, 14, 2, 0.4),
    ...collar(14, 16, 2, 'copper'),
    element([6.7, 7.2, 3], [9.3, 9.8, 13], 'iron'),
    element([6.2, 6.7, 6.25], [9.8, 10.3, 8.25], 'rotor'),
    element([4, 3, -0.5], [12, 6, 0.4], 'socket'),
]);
turbine.textures.socket = blockTexture('socket_idle');
const turbineItem = {
    parent: blockTexture('turbine_casing'),
    render_type: 'minecraft:translucent',
    elements: [
        ...turbine.elements,
        element([3.5, 7.7, 7], [12.5, 9.3, 7.6], 'rotor'),
        element([7.2, 4, 7.7], [8.8, 13, 8.3], 'rotor'),
    ],
};

const shaft = model('cast_iron', [
    ...collar(0, 2, 2.5, 'copper'),
    ...posts(2, 14, 2.5, 'iron'),
    ...windows(2, 14, 2.5, 0.7),
    ...collar(14, 16, 2.5, 'copper'),
]);

const collector = model('patina', [
    ...collar(14, 16, 1, 'patina'),
    element([1, 15, 1], [15, 15.125, 15], 'canopy', ['down', 'up']),
    element([0, 13.5, 0], [2, 14, 2], 'copper'),
    element([14, 13.5, 0], [16, 14, 2], 'copper'),
    element([0, 13.5, 14], [2, 14, 16], 'copper'),
    element([14, 13.5, 14], [16, 14, 16], 'copper'),
]);

function writeJson(file, contents) {
    const destination = path.join(artDirectory, file);
    fs.mkdirSync(path.dirname(destination), { recursive: true });
    fs.writeFileSync(destination, JSON.stringify(contents, null, 2) + '\n');
}

writeJson('models/block/turbine_casing.json', turbine);
writeJson('models/block/turbine.json', {
    parent: blockTexture('turbine_casing'),
    render_type: 'minecraft:translucent',
});
writeJson('models/block/turbine_active.json', {
    parent: blockTexture('turbine_casing'),
    render_type: 'minecraft:translucent',
    textures: { socket: blockTexture('socket_active') },
});
writeJson('models/block/shaft.json', shaft);
writeJson('models/block/collector.json', collector);

writeJson('models/item/turbine.json', turbineItem);
for (const block of ['shaft', 'collector']) {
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
for (const block of ['shaft', 'collector']) {
    writeJson(`blockstates/${block}.json`, { variants: { '': { model: blockTexture(block) } } });
}
