// Análise de tamanho exibida no gerador de app (packages/android/limitesTamanho.js): o
// limite de 4 GB do formato ZIP vale para o arquivo que o usuário recebe. No teste no
// celular é só o APK; ao publicar, é o zip com o AAB e o APK.
import { test } from 'node:test';
import assert from 'node:assert/strict';

// O módulo usa o tradutor global da interface (packages/i18n/nucleo.js)
globalThis._t = (texto, valores = {}) => texto.replace(/\{(\w+)\}/g, (_, nome) => String(valores[nome] ?? ''));
globalThis.I18N = { numero: (n, opcoes) => n.toLocaleString('pt-BR', opcoes) };

const { analisarTamanhoProjeto } = await import('../packages/android/limitesTamanho.js');

const GB = 1000 * 1000 * 1000;
const projeto = (bytes) => ({ midias: [['video/grande.mp4', { size: bytes }]] });
const bloqueios = (analise) => analise.avisos.filter(a => a.nivel === 'bloqueio');

test('testar: um APK de 2,5 GB não é bloqueado (o zip com AAB + APK não existe)', () => {
    assert.equal(bloqueios(analisarTamanhoProjeto({ ...projeto(2.5 * GB), somenteApk: true })).length, 0);
});

test('publicar: o mesmo projeto é bloqueado, porque o zip leva AAB + APK (~5 GB)', () => {
    const b = bloqueios(analisarTamanhoProjeto(projeto(2.5 * GB)));
    assert.equal(b.length, 1);
    assert.match(b[0].texto, /zip final/);
});

test('testar: um APK acima de 4 GB é bloqueado, com a mensagem do APK', () => {
    const b = bloqueios(analisarTamanhoProjeto({ ...projeto(4.5 * GB), somenteApk: true }));
    assert.equal(b.length, 1);
    assert.match(b[0].texto, /^O APK ficaria/);
});

test('testar: sem avisos da Google Play (pacotes de recursos, recusa do Play Console, dados móveis)', () => {
    const avisos = analisarTamanhoProjeto({ ...projeto(2 * GB), somenteApk: true }).avisos;
    assert.equal(avisos.filter(a => a.recusaPlay || a.codigo).length, 0);
    assert.ok(avisos.some(a => /salvar o APK/.test(a.texto)), 'aviso de espaço em disco fala do APK');
});
