// Contrato de dados do app Android nativo (dadosApp.js → Dados.kt): node --test tests/
import { test } from 'node:test';
import assert from 'node:assert/strict';

import { montarDadosApp, montarConfigApp, separarMidiasEmbutidas, VERSAO_DADOS_APP } from '../packages/exporters/dadosApp.js';

const entrada = {
    ID: 'e1', TERMO: 'yõ ~ yõtam', CLASSE: 'n.', CAMPO_SEMANTICO: 'Animais',
    DESCRICAO_ENTRADA: 'Ave de rapina.', _ORDEM: 3, _ORDEM_ALFA: 7, _LETRA: 'Y',
    AUDIO: 'audio/yo.mp3 ~ audio/yotam.mp3', AUDIO_TIPOS: 'audio ~ audio',
    SIGNIFICADOS: [{
        TRADUCAO: 'gavião', DESCRICAO: '',
        EXEMPLOS: [{ TRANS: 'yõ ka', TRAD: 'o gavião voa', AUDIO: 'audio/ex1.mp3 ~ ex2.mp3' }],
        TEXTOS_ESTRUTURADOS: [{
            TITULO_BASE: 'História',
            VARIACOES: [{ FRASES: [
                { ORIGINAL: 'frase um', TRADUCAO: 'um', AUDIO_ARQUIVO: 'f1.mp3' },
                { ORIGINAL: 'frase dois', TRADUCAO: 'dois', AUDIO_ARQUIVO: 'f2.mp3' },
                { ORIGINAL: 'sem áudio', TRADUCAO: 'três' },
            ] }],
        }],
    }],
};

test('versão 2: descrição, letra e ordem A–Z, áudios dos exemplos e das frases', () => {
    const { versao, entradas: [e] } = montarDadosApp([entrada], { midias: { 'f2.mp3': 'textos/f2.mp3' } });
    assert.equal(versao, VERSAO_DADOS_APP);
    assert.equal(versao, 2);
    assert.equal(e.descricao, 'Ave de rapina.');
    assert.equal(e.letra, 'Y');
    assert.equal(e.ordemAlfa, 7);
    assert.equal(e.ordem, 3);
    const ex = e.acepcoes[0].exemplos[0];
    assert.deepEqual(ex.audios, ['audio/ex1.mp3', 'audio/ex2.mp3']);
    assert.equal(ex.audio, 'audio/ex1.mp3');
    assert.deepEqual(e.acepcoes[0].textos[0].frases.map(f => f.audio), ['audio/f1.mp3', 'textos/f2.mp3', '']);
});

test('sem letra e ordem alfabética: valores vazios', () => {
    const [e] = montarDadosApp([{ ID: 'x', TERMO: 'a' }]).entradas;
    assert.equal(e.letra, '');
    assert.equal(e.ordemAlfa, -1);
    assert.equal(e.descricao, '');
});

test('config: licença por link conhecida, por texto e ausente; ordem das letras', () => {
    const link = montarConfigApp({ licencaModo: 'link', licencaUrl: 'https://creativecommons.org/licenses/by/4.0/', ordemLetras: ['A', 'Y'] });
    assert.equal(link.licenca.modo, 'link');
    assert.equal(link.licenca.rotulo, 'CC BY 4.0');
    assert.match(link.licenca.nome, /Creative Commons/);
    assert.deepEqual(link.ordemLetras, ['A', 'Y']);
    const arquivo = montarConfigApp({ licencaTexto: 'Uso livre.\n\nCite a fonte.' });
    assert.equal(arquivo.licenca.modo, 'arquivo');
    assert.equal(arquivo.licenca.texto, 'Uso livre.\n\nCite a fonte.');
    const nenhuma = montarConfigApp({});
    assert.equal(nenhuma.licenca.texto, '');
    assert.equal(nenhuma.licenca.url, '');
    assert.deepEqual(nenhuma.ordemLetras, []);
});

test('config: citação com o título em negrito, escapada; citação livre com quebras de linha', () => {
    const padrao = montarConfigApp({ tituloHtml: 'Dicionário <Kaxi>', autor: 'Ana', versao: '2', ano: '2026' });
    assert.equal(padrao.citacaoHtml, 'Ana. <strong>Dicionário &lt;Kaxi&gt;</strong>. Versão 2. 2026.');
    const livre = montarConfigApp({ referencia: 'Linha 1\nLinha 2' });
    assert.equal(livre.citacaoHtml, 'Linha 1<br>Linha 2');
    assert.equal(montarConfigApp({ referenciasHtml: '<p>Ref</p>' }).referenciasHtml, '<p>Ref</p>');
});

test('mídias em base64 (textos.json antigos) viram arquivos em assets/', () => {
    const mp3 = Uint8Array.from([0x49, 0x44, 0x33, 4, 0, 0, 0xff, 0xfb]);
    const b64 = (bytes) => btoa(String.fromCharCode(...bytes));
    const dataMp3 = `data:audio/mp3;base64,${b64(mp3)}`;
    const dataPng = `data:image/png;base64,${b64([0x89, 0x50, 0x4e, 0x47])}`;
    const dados = montarDadosApp([{
        ID: 'd', TERMO: 'dog',
        SIGNIFICADOS: [{
            TRADUCAO: 'cachorro',
            EXEMPLOS: [{ TRANS: 'ex', TRAD: 'ex', AUDIO: dataMp3 }],
            IMAGENS: [{ ARQUIVO: dataPng }],
            TEXTOS_ESTRUTURADOS: [{ TITULO_BASE: 'T', VARIACOES: [{ FRASES: [
                { ORIGINAL: 'um', TRADUCAO: 'um', AUDIO_ARQUIVO: dataMp3 },
                { ORIGINAL: 'dois', TRADUCAO: 'dois', AUDIO_ARQUIVO: 'f2.mp3' },
                { ORIGINAL: 'três', TRADUCAO: 'três', AUDIO_ARQUIVO: 'data:audio/mp3;base64,@@@' },
            ] }] }],
        }],
    }]);
    const arquivos = separarMidiasEmbutidas(dados);
    const a = dados.entradas[0].acepcoes[0];
    const [f1, f2, f3] = a.textos[0].frases.map(f => f.audio);
    assert.match(f1, /^audio\/embutido_[0-9a-f]{8}\.mp3$/);
    assert.equal(f2, 'audio/f2.mp3');
    assert.equal(f3, '', 'base64 inválido: a frase fica sem áudio');
    // O mesmo áudio repetido vira um só arquivo
    assert.deepEqual(a.exemplos[0].audios, [f1]);
    assert.equal(a.exemplos[0].audio, f1);
    assert.match(a.imagens[0].arquivo, /^foto\/embutido_[0-9a-f]{8}\.png$/);
    assert.equal(arquivos.size, 2);
    assert.deepEqual([...arquivos.get(f1)], [...mp3]);
    assert.ok(!JSON.stringify(dados).includes('data:'));
});

test('sem mídias em base64: nada muda', () => {
    const dados = montarDadosApp([entrada]);
    const antes = JSON.stringify(dados);
    assert.equal(separarMidiasEmbutidas(dados).size, 0);
    assert.equal(JSON.stringify(dados), antes);
});
