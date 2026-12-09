// Limites de tamanho do gerador de app (packages/android/limitesTamanho.js):
// - análise exibida no modal: o limite de 4 GB do formato ZIP vale para o arquivo que o
//   usuário recebe (no teste no celular só o APK; ao publicar, o zip com o AAB e o APK);
// - plano de entrega do Play Asset Delivery: módulo base, pacotes na instalação, logo
//   depois (fast-follow) e sob demanda (on-demand).
import { test } from 'node:test';
import assert from 'node:assert/strict';

// O módulo usa o tradutor global da interface (packages/i18n/nucleo.js)
globalThis._t = (texto, valores = {}) => texto.replace(/\{(\w+)\}/g, (_, nome) => String(valores[nome] ?? ''));
globalThis.I18N = { numero: (n, opcoes) => n.toLocaleString('pt-BR', opcoes) };

const { analisarTamanhoProjeto, planejarEntrega, planoTemEtapas, gerarIndiceMidias, ENTREGA, LIMITES } = await import('../packages/android/limitesTamanho.js');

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

// ---------------------------------------------------------------------------------------
// Plano de entrega (planejarEntrega)

const MB = 1000 * 1000;

// Monta as mídias e a classificação: cada item é [caminho, MB, papel?, categoria?]
function midias(...itens) {
    const lista = itens.map(([caminho, mb]) => [caminho, { size: mb * MB }]);
    const classificacao = new Map(itens.filter(i => i[2]).map(([caminho, , papel, categoria]) => [caminho, { papel, categoria }]));
    return { midias: lista, classificacao };
}
// N arquivos iguais numa categoria
const varios = (prefixo, n, mb, papel, categoria) =>
    Array.from({ length: n }, (_, i) => [`${prefixo}${i}.mp3`, mb, papel, categoria]);
const pacotesDe = (plano, entrega) => plano.pacotes.filter(p => p.entrega === entrega);
const recusas = (plano) => plano.avisos.filter(a => a.recusaPlay);

test('projeto pequeno: tudo no módulo base, sem pacotes de recursos', () => {
    const plano = planejarEntrega({ ...midias(['foto/a.jpg', 50], ['audio/a.mp3', 100]), tamanhoHtml: 10 * MB });
    assert.equal(plano.pacotes.length, 0);
    assert.deepEqual(plano.base, { tamanho: 150 * MB, quantidade: 2 });
    assert.equal(plano.destinos.size, 0);
    assert.equal(planoTemEtapas(plano), false);
    // HTML + template (1 MB) + mídias
    assert.equal(plano.totais[ENTREGA.INSTALACAO], 161 * MB);
});

test('acima de 450 MB sem "baixar depois": as mídias vão num pacote separado na instalação', () => {
    const plano = planejarEntrega(midias(['foto/a.jpg', 200], ['audio/a.mp3', 300]));
    assert.equal(plano.base.quantidade, 0);
    assert.deepEqual(plano.pacotes.map(p => [p.nome, p.entrega]), [['midia_pack', ENTREGA.INSTALACAO]]);
    assert.equal(plano.destinos.get('audio/a.mp3'), 'midia_pack');
    assert.equal(planoTemEtapas(plano), false);
});

test('exatamente no limite do módulo base: continua no módulo base', () => {
    const plano = planejarEntrega({ ...midias(['foto/a.jpg', 440]), tamanhoHtml: 10 * MB });
    assert.equal(plano.pacotes.length, 0);
});

test('instalação acima de 1,5 GB: pacotes de instalação de até 1,5 GB cada', () => {
    const plano = planejarEntrega(midias(['video/a.mp4', 1000], ['video/b.mp4', 1000], ['video/c.mp4', 400]));
    assert.deepEqual(plano.pacotes.map(p => p.nome), ['midia_pack', 'midia_pack_2']);
    assert.ok(plano.pacotes.every(p => p.tamanho <= LIMITES.pacoteRecursos));
    assert.ok(plano.pacotes.every(p => p.entrega === ENTREGA.INSTALACAO));
});

test('baixar depois: imagens sempre na instalação e pronúncias por campo semântico inteiro', () => {
    const plano = planejarEntrega({ etapas: true, ...midias(
        ['foto/a.jpg', 50, 'imagem'],
        ...varios('audio/animais', 3, 20, 'pronuncia', 'Animais'),   // 60 MB
        ...varios('audio/casa', 3, 20, 'pronuncia', 'Casa'),         // 60 MB
        ...varios('audio/corpo', 3, 20, 'pronuncia', 'Corpo'),       // 60 MB: não cabe nos 30 MB que sobram
        ...varios('audio/ex', 5, 20, 'exemplo', 'Animais'),          // 100 MB
    ) });
    // Orçamento de 200 MB: imagens (50) + Animais (60) + Casa (60) = 170 MB
    assert.equal(plano.destinos.has('foto/a.jpg'), false);
    assert.equal(plano.destinos.has('audio/animais0.mp3'), false);
    assert.equal(plano.destinos.has('audio/casa0.mp3'), false);
    // Corpo vai inteiro para depois, junto com os exemplos (áudios até 500 MB: logo depois)
    assert.equal(plano.destinos.get('audio/corpo0.mp3'), 'midia_ff_1');
    assert.equal(plano.destinos.get('audio/corpo2.mp3'), 'midia_ff_1');
    assert.equal(plano.destinos.get('audio/ex0.mp3'), 'midia_ff_1');
    assert.equal(plano.totais[ENTREGA.INSTALACAO], 171 * MB);
    assert.equal(plano.totais[ENTREGA.SEGUIDA], 160 * MB);
    assert.equal(planoTemEtapas(plano), true);
});

test('baixar depois: pronúncias têm prioridade sobre os exemplos', () => {
    const plano = planejarEntrega({ etapas: true, ...midias(
        ...varios('audio/pron', 5, 20, 'pronuncia', 'Animais'),   // 100 MB: cabe
        ...varios('audio/ex', 10, 20, 'exemplo', 'Animais'),      // 200 MB: não cabe
    ) });
    assert.equal(plano.destinos.has('audio/pron0.mp3'), false);
    const ff = pacotesDe(plano, ENTREGA.SEGUIDA);
    assert.deepEqual(ff.map(p => p.rotulo), ['Áudios de exemplos']);
    assert.equal(ff[0].arquivos.length, 10);
});

test('baixar depois: tudo cabendo no orçamento, nada é baixado depois', () => {
    const plano = planejarEntrega({ etapas: true, ...midias(['foto/a.jpg', 50, 'imagem'], ['audio/a.mp3', 100, 'pronuncia', 'Animais']) });
    assert.equal(plano.pacotes.length, 0);
    assert.equal(planoTemEtapas(plano), false);
});

test('baixar depois: áudios acima de 500 MB ficam sob demanda, um pacote por campo semântico', () => {
    const plano = planejarEntrega({ etapas: true, ...midias(
        ...varios('audio/animais', 10, 30, 'pronuncia', 'Animais'),  // 300 MB
        ...varios('audio/casa', 10, 30, 'pronuncia', 'Casa'),        // 300 MB
    ) });
    // Orçamento de 200 MB: nenhum campo cabe inteiro, e os áudios somam 600 MB
    assert.equal(pacotesDe(plano, ENTREGA.SEGUIDA).length, 0);
    const od = pacotesDe(plano, ENTREGA.DEMANDA);
    assert.deepEqual(od.map(p => [p.nome, p.categorias]), [['midia_od_1', ['Animais']], ['midia_od_2', ['Casa']]]);
    assert.equal(od[0].rotulo, 'Áudios — Animais');
});

test('baixar depois: campo semântico acima de 500 MB é dividido em partes numeradas', () => {
    const plano = planejarEntrega({ etapas: true, ...midias(...varios('audio/animais', 12, 100, 'pronuncia', 'Animais')) });
    const od = pacotesDe(plano, ENTREGA.DEMANDA);
    assert.ok(od.length >= 3);
    assert.ok(od.every(p => p.tamanho <= 500 * MB));
    assert.deepEqual(od.map(p => p.parte), od.map((_, i) => i + 1));
    assert.ok(od.every(p => p.partes === od.length));
});

test('baixar depois: vídeos que cabem no que sobrou do orçamento vão na instalação', () => {
    const plano = planejarEntrega({ etapas: true, ...midias(['foto/a.jpg', 50, 'imagem'], ['video/a.mp4', 100, 'video']) });
    assert.equal(plano.destinos.has('video/a.mp4'), false);
});

test('baixar depois: vídeos que não cabem vão logo depois em projeto de até 1 GB', () => {
    const plano = planejarEntrega({ etapas: true, ...midias(['foto/a.jpg', 100, 'imagem'], ['video/a.mp4', 400, 'video']) });
    const ff = pacotesDe(plano, ENTREGA.SEGUIDA);
    assert.deepEqual(ff.map(p => p.rotulo), ['Vídeos']);
    assert.equal(plano.destinos.get('video/a.mp4'), ff[0].nome);
});

test('baixar depois: vídeos que não cabem vão sob demanda em projeto acima de 1 GB', () => {
    const plano = planejarEntrega({ etapas: true, ...midias(['foto/a.jpg', 100, 'imagem'], ['video/a.mp4', 600, 'video'], ['video/b.mp4', 600, 'video']) });
    assert.equal(pacotesDe(plano, ENTREGA.SEGUIDA).length, 0);
    assert.ok(pacotesDe(plano, ENTREGA.DEMANDA).every(p => p.rotulo.startsWith('Vídeos')));
});

test('baixar depois: imagens acima do orçamento continuam na instalação, com aviso', () => {
    const plano = planejarEntrega({ etapas: true, ...midias(['foto/a.jpg', 300, 'imagem'], ['audio/a.mp3', 50, 'pronuncia', 'Animais']) });
    assert.equal(plano.destinos.has('foto/a.jpg'), false);
    assert.equal(plano.destinos.get('audio/a.mp3'), 'midia_ff_1');
    assert.ok(plano.avisos.some(a => a.nivel === 'atencao' && /imagens somam/.test(a.texto)));
    assert.equal(recusas(plano).length, 0);
});

test('baixar depois: o limite de instalação vem da opção "orcamento"', () => {
    const itens = midias(['foto/a.jpg', 50, 'imagem'], ...varios('audio/a', 5, 20, 'pronuncia', 'Animais'));
    assert.equal(planoTemEtapas(planejarEntrega({ etapas: true, orcamento: 100 * MB, ...itens })), true);
    assert.equal(planoTemEtapas(planejarEntrega({ etapas: true, orcamento: 300 * MB, ...itens })), false);
});

test('HTML pronto (sem classificação): áudios contam como pronúncias e imagens pelo tipo do arquivo', () => {
    const plano = planejarEntrega({ etapas: true, ...midias(['foto/a.jpg', 150], ['audio/a.mp3', 100]) });
    assert.equal(plano.destinos.has('foto/a.jpg'), false);
    assert.deepEqual(pacotesDe(plano, ENTREGA.SEGUIDA).map(p => p.rotulo), ['Áudios']);
});

test('arquivo acima de 1,5 GB: aviso de recusa da Play', () => {
    const plano = planejarEntrega(midias(['video/a.mp4', 1600]));
    assert.equal(recusas(plano).length, 1);
    assert.match(recusas(plano)[0].texto, /video\/a\.mp4/);
});

test('instalação acima de 4 GB: aviso de recusa da Play', () => {
    const plano = planejarEntrega(midias(...Array.from({ length: 5 }, (_, i) => [`video/v${i}.mp4`, 1000])));
    assert.equal(recusas(plano).length, 1);
    assert.match(recusas(plano)[0].texto, /acima de 4 GB/);
});

test('muitos campos semânticos: pacotes sob demanda são juntados para caber no limite de pacotes', () => {
    const plano = planejarEntrega({ etapas: true, ...midias(
        ...Array.from({ length: 120 }, (_, i) => [`audio/c${i}.mp3`, 10, 'pronuncia', `Campo ${i}`]),  // 1,2 GB
    ) });
    assert.ok(plano.pacotes.length <= LIMITES.pacotesMax, `${plano.pacotes.length} pacotes`);
    assert.ok(pacotesDe(plano, ENTREGA.DEMANDA).some(p => p.categorias.length > 1));
    assert.equal(recusas(plano).length, 0);
    // Todo arquivo fora da instalação tem um pacote
    const fora = plano.pacotes.flatMap(p => p.arquivos);
    assert.equal(new Set(fora).size, fora.length);
});

test('mais pacotes do que o limite mesmo juntando: aviso de recusa da Play', () => {
    const plano = planejarEntrega({ etapas: true, ...midias(
        ...Array.from({ length: LIMITES.pacotesMax + 5 }, (_, i) => [`audio/c${i}.mp3`, 1400, 'pronuncia', `Campo ${i}`]),
    ) });
    assert.equal(plano.pacotes.length, LIMITES.pacotesMax + 5);
    assert.ok(recusas(plano).some(a => /pacotes de recursos, acima do limite/.test(a.texto)));
});

test('midias-index.json: só os arquivos baixados depois, com pacote e tamanho', () => {
    const { midias: lista, classificacao } = midias(['foto/a.jpg', 150, 'imagem'], ['audio/a.mp3', 100, 'pronuncia', 'Animais']);
    const plano = planejarEntrega({ etapas: true, midias: lista, classificacao });
    const indice = gerarIndiceMidias(plano, new Map(lista));
    assert.equal(indice.versao, 1);
    assert.deepEqual(indice.arquivos, { 'audio/a.mp3': ['midia_ff_1', 100 * MB] });
    assert.deepEqual(indice.pacotes.map(p => [p.nome, p.entrega, p.quantidade]), [['midia_ff_1', ENTREGA.SEGUIDA, 1]]);
});
