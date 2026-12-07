// Templates compilados em vendor/android: o gerador troca o ícone do launcher gravando
// res/mipmap-<densidade>-v4/ic_launcher*.png (packages/android/injetorAab.js). Se o build
// encurtar os caminhos dos recursos (res/0H.png), o app sai com o ícone padrão do template.
import { test } from 'node:test';
import assert from 'node:assert/strict';
import { readFileSync } from 'node:fs';

import { DENSIDADES_ANDROID } from '../packages/core/iconeUtil.js';

// Nomes das entradas, lidos do diretório central do ZIP (sem descompactar nada)
function nomesDoZip(bytes) {
    const dv = new DataView(bytes.buffer, bytes.byteOffset, bytes.byteLength);
    let fim = bytes.length - 22;
    while (fim >= 0 && dv.getUint32(fim, true) !== 0x06054b50) fim--;
    assert.ok(fim >= 0, 'fim do diretório central não encontrado');
    const total = dv.getUint16(fim + 10, true);
    let pos = dv.getUint32(fim + 16, true);
    const nomes = [];
    for (let i = 0; i < total; i++) {
        const tamNome = dv.getUint16(pos + 28, true);
        nomes.push(new TextDecoder().decode(bytes.subarray(pos + 46, pos + 46 + tamNome)));
        pos += 46 + tamNome + dv.getUint16(pos + 30, true) + dv.getUint16(pos + 32, true);
    }
    return nomes;
}

const TEMPLATES = [
    ['template.apk', 'res/'],
    ['template.aab', 'base/res/'],
    ['template-nativo.apk', 'res/'],
    ['template-nativo.aab', 'base/res/'],
];

for (const [arquivo, resDir] of TEMPLATES) {
    test(`${arquivo} tem os ícones do launcher nos caminhos que o gerador substitui`, () => {
        const nomes = nomesDoZip(readFileSync(new URL(`../vendor/android/${arquivo}`, import.meta.url)));
        for (const { pasta } of Object.values(DENSIDADES_ANDROID)) {
            for (const nome of ['ic_launcher.png', 'ic_launcher_round.png']) {
                const caminho = `${resDir}mipmap-${pasta}-v4/${nome}`;
                assert.ok(nomes.includes(caminho), `${arquivo}: falta ${caminho}`);
            }
        }
    });
}
