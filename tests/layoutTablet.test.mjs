// Layout de app × desktop no template HTML (config/templates/html-cards/template.html).
// O template escolhe o layout de app pela @media "(max-width: 768px), (pointer: coarse)" e o
// gerador de capturas da Play Store (packages/android/geradorCapturas.js) troca esse texto
// exato para fotografar o tablet num iframe com mouse. Se um dos lados mudar sem o outro, a
// captura de tablet volta a sair com o layout de desktop — estes testes pegam isso.
import { test } from 'node:test';
import assert from 'node:assert/strict';
import { readFileSync } from 'node:fs';

import { comoTelaDeToque } from '../packages/android/geradorCapturas.js';

const template = readFileSync(new URL('../config/templates/html-cards/template.html', import.meta.url), 'utf8');

test('o template usa a @media de app e a de desktop com os textos que o gerador de capturas troca', () => {
    assert.ok(template.includes('@media (max-width: 768px), (pointer: coarse) {'), '@media do layout de app');
    assert.ok(
        template.includes('@media (min-width: 769px) and (pointer: fine), (min-width: 769px) and (pointer: none) {'),
        '@media do layout de desktop',
    );
    assert.ok(template.includes("const MQ_APP = '(max-width: 768px), (pointer: coarse)';"), 'MQ_APP do JavaScript');
});

test('o template não decide mais o layout só pela largura de 768px', () => {
    assert.ok(!/@media\s*\(max-width:\s*768px\)\s*\{/.test(template), '@media (max-width: 768px) sozinha');
    assert.ok(!/@media\s*\(min-width:\s*769px\)\s*\{/.test(template), '@media (min-width: 769px) sozinha');
    assert.ok(!/innerWidth\s*[<>]=?\s*768/.test(template), 'innerWidth comparado com 768');
    assert.ok(!/matchMedia\('\(max-width: 768px\)'\)/.test(template), "matchMedia('(max-width: 768px)')");
});

test('comoTelaDeToque força o layout de app no template', () => {
    const html = comoTelaDeToque(template);
    assert.ok(html.includes('@media all {'), 'bloco de app sempre ativo');
    assert.ok(html.includes('@media not all {'), 'bloco de desktop nunca ativo');
    assert.ok(html.includes("const MQ_APP = 'all';"), 'MQ_APP do JavaScript sempre verdadeiro');
    assert.ok(!html.includes('(max-width: 768px), (pointer: coarse)'), 'nenhuma @media de app sobrou');
});

test('comoTelaDeToque não mexe em HTML de templates antigos', () => {
    const antigo = '<style>@media (max-width: 768px) { .a { color: red } }</style>';
    assert.equal(comoTelaDeToque(antigo), antigo);
});
