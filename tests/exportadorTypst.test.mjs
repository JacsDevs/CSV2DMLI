// Exportador Typst: escape de strings literais (#index e #metadata): node --test tests/
import { test } from 'node:test';
import assert from 'node:assert/strict';
import { readFileSync } from 'node:fs';

import ConstrutorBancoDados from '../packages/core/construtorBancoDados.js';
import ExportadorTypst from '../packages/exporters/exportadorTypst.js';

function criarBanco(linhas) {
    const vfs = { obterArquivo: () => null, textosExtra: {} };
    return new ConstrutorBancoDados(vfs).normalizarDados(linhas, true);
}

test('escaparStringTypst mantém pontuação sem barra invertida e escapa apenas \\, " e quebras de linha', () => {
    const exp = new ExportadorTypst({ bancoDados: null });
    assert.equal(exp.escaparStringTypst('casa; moradia'), 'casa; moradia');
    assert.equal(exp.escaparStringTypst('olá! tudo bem? a/b: c_d *e*'), 'olá! tudo bem? a/b: c_d *e*');
    assert.equal(exp.escaparStringTypst('dizer "oi" e \\fim'), 'dizer \\"oi\\" e \\\\fim');
    assert.equal(exp.escaparStringTypst('linha 1\r\nlinha 2\nlinha 3'), 'linha 1 linha 2 linha 3');
    assert.equal(exp.escaparStringTypst(''), '');
    assert.equal(exp.escaparStringTypst(null), '');
});

test('Typst: #index e #metadata usam escape de string (sem \\ antes de ; ou outros sinais)', () => {
    const db = criarBanco([
        {
            camposBasicos: {
                TRADUCAO_SIGNIFICADO: 'casa; "moradia" / abrigo?',
            },
            variacoes: [{ item: 'kaxi_1; a' }],
            exemplos: [],
            imagens: [],
        },
    ]);
    const exp = new ExportadorTypst({ bancoDados: db });
    exp.templateEntrada = readFileSync(new URL('../config/templates/typst/entrada.typ', import.meta.url), 'utf8');

    const entrada = Object.values(db.entradas)[0];
    const typ = exp.gerarEntradaTypst(entrada);

    assert.ok(typ.includes('#index("casa; \\"moradia\\" / abrigo? (kaxi_1; a)")'), typ);
    assert.ok(typ.includes('#metadata("kaxi_1; a") <dict-word>'), typ);
    // No corpo em markup o escape continua ativo para caracteres especiais do Typst
    assert.ok(typ.includes('*kaxi\\_1\\; a*'), typ);
});

test('Typst: fallback sem templateEntrada também usa escape de string em <dict-word>', () => {
    const db = criarBanco([
        {
            camposBasicos: { TRADUCAO_SIGNIFICADO: 'peixe; pescado' },
            variacoes: [{ item: 'pira; "x"' }],
            exemplos: [],
            imagens: [],
        },
    ]);
    const exp = new ExportadorTypst({ bancoDados: db });
    const entrada = Object.values(db.entradas)[0];
    const typ = exp.gerarEntradaTypst(entrada);

    assert.ok(typ.includes('#metadata("pira; \\"x\\"") <dict-word>'), typ);
});

test('Typst: template desativa smartquote e smart-punctuation do cmarker para preservar aspas retas', () => {
    const template = readFileSync(new URL('../config/templates/typst/template.typ', import.meta.url), 'utf8');
    assert.match(template, /#set\s+smartquote\s*\(\s*enabled:\s*false\s*\)/);
    const chamadasRender = template.match(/#render\([^)]*\)/g) || [];
    assert.ok(chamadasRender.length >= 2, 'esperava chamadas #render() para Introdução e Licença');
    for (const chamada of chamadasRender) {
        assert.match(chamada, /smart-punctuation:\s*false/, chamada);
    }
});
