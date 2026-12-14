// Contrato de dados com o app Android nativo (android-template-nativo/), versão 2.
//
//   assets/dados.json   → montarDadosApp(): as entradas, no formato de Dados.kt
//   assets/config.json  → montarConfigApp(): nome, créditos, introdução, citação, licença, ordem
//                         das categorias e das letras, e cores do tema
//
// Versão 2 (o app lê também a 1, com valores padrão): descricao, letra e ordemAlfa da entrada,
// exemplos com vários áudios (audios), áudio das frases dos textos, licença e ordemLetras.
//
// As entradas de entrada são as mesmas que vão para o HTML (extrairDadosEntrada em
// exportadorBase.js, já com os caminhos de mídia relativos: "audio/x.mp3", "foto/y.jpg"...).
// Só funções puras: o mesmo módulo serve ao gerador no navegador e aos testes em Node.

import { renderizarReferenciasAbnt } from '../core/bibliografiaAbnt.js';
import { identificarLicenca } from '../core/licencas.js';

export const VERSAO_DADOS_APP = 2;

const texto = (v) => (v === undefined || v === null) ? '' : String(v).trim();
const escapar = (v) => texto(v).replace(/&/g, '&amp;').replace(/</g, '&lt;').replace(/>/g, '&gt;').replace(/"/g, '&quot;');
const lista = (v) => Array.isArray(v) ? v : [];

// "a ~ b ~ c" → ['a', 'b', 'c'] (separador usado em AUDIO / AUDIO_TIPOS)
const separar = (v) => texto(v) ? texto(v).split(/\s*~\s*/) : [];

const EXT_VIDEO = /\.(mp4|webm|mov|m4v|mkv|ogv|avi)$/i;

// Pronúncia com vários arquivos na mesma célula ("x.mp3|x.mp4"): o sistema só separa o "|"
// quando o termo também tem variações, então o caminho chega inteiro (e com a pasta do
// primeiro arquivo). Cada arquivo vira uma pronúncia, com a pasta e o tipo pela extensão.
function pronuncias(arquivo, tipo) {
    if (!arquivo.includes('|')) return [{ arquivo, tipo }];
    return arquivo.split('|').map(p => p.trim()).filter(Boolean).map(p => {
        const nome = p.split('/').pop();
        const ehVideo = EXT_VIDEO.test(nome);
        return { arquivo: `${ehVideo ? 'video' : 'audio'}/${nome}`, tipo: ehVideo ? 'video' : 'audio' };
    });
}

// Caminho de uma mídia como o resolverMidia() do HTML: o mapa de mídias do exportador
// (nome no CSV → caminho no pacote) e, sem ele, a pasta padrão do tipo.
function resolverMidia(nome, pasta, midias) {
    const n = texto(nome);
    if (!n) return '';
    if (/^(https?:|data:|blob:)/i.test(n) || n.startsWith(pasta + '/')) return n;
    const mapeado = midias && typeof midias[n] === 'string' ? midias[n] : '';
    if (mapeado && !/^(data:|blob:)/.test(mapeado)) return mapeado;
    return /[\/\\]/.test(n) ? n : `${pasta}/${n}`;
}

function converterTexto(t, midias) {
    const frases = [];
    for (const variacao of lista(t.VARIACOES)) {
        for (const f of lista(variacao.FRASES)) {
            if (texto(f.ORIGINAL) || texto(f.TRADUCAO)) {
                frases.push({ original: texto(f.ORIGINAL), traducao: texto(f.TRADUCAO), audio: resolverMidia(f.AUDIO_ARQUIVO, 'audio', midias) });
            }
        }
    }
    return {
        titulo: texto(t.TITULO_EXIBICAO) || texto(t.TITULO_BASE),
        naoLiteral: texto(t.TEXTO_NAO_LITERAL),
        frases,
    };
}

function converterEntrada(e, indice, midias) {
    const audios = separar(e.AUDIO);
    const tipos = separar(e.AUDIO_TIPOS);
    // Subcampos por posição (SUB_CAMPO_SEMANTICO, _1 … _6), como o HTML compara nível a nível
    // ao montar os títulos dos grupos; só as posições vazias no fim são cortadas.
    const subcategorias = ['SUB_CAMPO_SEMANTICO', ...[1, 2, 3, 4, 5, 6].map(n => `SUB_CAMPO_SEMANTICO_${n}`)].map(k => texto(e[k]));
    while (subcategorias.length && !subcategorias[subcategorias.length - 1]) subcategorias.pop();
    return {
        id: texto(e.ID) || String(indice + 1),
        // Posição definida na etapa Estrutura (ordem das entradas e alfabeto da língua)
        ordem: e._ORDEM ?? indice,
        // "Organizar de A a Z": letra inicial no alfabeto da língua e posição nessa ordem
        letra: texto(e._LETRA),
        ordemAlfa: typeof e._ORDEM_ALFA === 'number' ? e._ORDEM_ALFA : -1,
        termo: texto(e.TERMO),
        classe: texto(e.CLASSE),
        categoria: texto(e.CAMPO_SEMANTICO),
        subcategoria: subcategorias.find(Boolean) || '',
        subcategorias,
        fonemica: texto(e.FONEMICA),
        fonetica: texto(e.FONETICA),
        descricao: texto(e.DESCRICAO_ENTRADA),
        pronuncias: audios.flatMap((arquivo, i) => pronuncias(arquivo, tipos[i] === 'video' ? 'video' : 'audio')).filter(p => p.arquivo),
        relacionados: texto(e.ITENS_RELACIONADOS),
        // Mesmas relações, por tipo e com o id da entrada de destino (para links no app)
        relacoes: lista(e.RELACOES).map(g => ({
            rotulo: texto(g.ROTULO),
            itens: lista(g.ITENS).map(i => ({ termo: texto(i.TERMO), id: texto(i.ALVO) })),
        })),
        acepcoes: lista(e.SIGNIFICADOS).map(s => ({
            numero: texto(s.NUMERO),
            traducao: texto(s.TRADUCAO),
            descricao: texto(s.DESCRICAO),
            // Vários áudios na mesma célula ("a.mp3 ~ b.mp3"), um botão para cada, como no HTML;
            // "audio" fica com o primeiro, para apps da versão 1
            exemplos: lista(s.EXEMPLOS).map(x => {
                const audios = separar(x.AUDIO).map(a => resolverMidia(a, 'audio', midias)).filter(Boolean);
                return { texto: texto(x.TRANS), traducao: texto(x.TRAD), audio: audios[0] || '', audios };
            }).filter(x => x.texto || x.traducao || x.audio),
            imagens: lista(s.IMAGENS).map(i => ({ arquivo: texto(i.ARQUIVO), legenda: texto(i.LEGENDA) })).filter(i => i.arquivo),
            videos: lista(s.VIDEOS).map(v => texto(v.ARQUIVO)).filter(Boolean),
            extras: lista(s.EXTRAS).map(x => texto(x.TEXTO)).filter(Boolean),
            textos: lista(s.TEXTOS_ESTRUTURADOS).map(t => converterTexto(t, midias)),
        })),
    };
}

/**
 * @param {Array<object>} entradas - entradas convertidas por extrairDadosEntrada (com ID)
 * @param {{ midias?: Object<string, string> }} [opcoes] - mapa de mídias do exportador
 *        (nome no CSV → caminho), para as mídias que extrairDadosEntrada não resolve (frases)
 * @returns {{ versao: number, entradas: Array<object> }}
 */
export function montarDadosApp(entradas, opcoes = {}) {
    const convertidas = entradas.map((e, i) => converterEntrada(e, i, opcoes.midias));
    // IDs repetidos quebrariam a lista do app (chaves únicas): o repetido ganha sufixo
    const vistos = new Set();
    for (const e of convertidas) {
        let id = e.id;
        for (let n = 2; vistos.has(id); n++) id = `${e.id}-${n}`;
        e.id = id;
        vistos.add(id);
    }
    return { versao: VERSAO_DADOS_APP, entradas: convertidas };
}

// ─── Mídias embutidas (data: URI) ───────────────────────────────────────────
// Textos estruturados antigos (textos.json do Programa para Tratamento de Mídias) podem trazer
// o áudio das frases em base64 ("data:audio/mp3;base64,..."). O app nativo trata cada mídia
// como um arquivo dos assets, e o Android encerra o app ao abrir um nome de arquivo acima de
// 64 KB. Por isso cada data: vira um arquivo de verdade ("audio/embutido_<hash>.mp3") e o
// dados.json fica só com o caminho.

const PASTA_POR_TIPO = { audio: 'audio', image: 'foto', video: 'video' };
const EXTENSAO_POR_MIME = {
    'audio/mp3': 'mp3', 'audio/mpeg': 'mp3', 'audio/mpeg3': 'mp3', 'audio/x-mpeg-3': 'mp3',
    'audio/wav': 'wav', 'audio/x-wav': 'wav', 'audio/wave': 'wav', 'audio/ogg': 'ogg',
    'audio/opus': 'opus', 'audio/mp4': 'm4a', 'audio/m4a': 'm4a', 'audio/x-m4a': 'm4a',
    'audio/aac': 'aac', 'audio/webm': 'webm', 'audio/flac': 'flac',
    'image/jpeg': 'jpg', 'image/jpg': 'jpg', 'image/png': 'png', 'image/webp': 'webp', 'image/gif': 'gif',
    'video/mp4': 'mp4', 'video/webm': 'webm', 'video/quicktime': 'mov', 'video/ogg': 'ogv',
};

// FNV-1a 32 bits: nome estável para o mesmo conteúdo (o mesmo áudio repetido vira um só arquivo)
function hashTexto(s) {
    let h = 0x811c9dc5;
    for (let i = 0; i < s.length; i++) {
        h ^= s.charCodeAt(i);
        h = Math.imul(h, 0x01000193);
    }
    return (h >>> 0).toString(16).padStart(8, '0');
}

// "data:<mime>[;param][;base64],<dados>" → { mime, bytes }; null se não for um data: válido
function decodificarDataUri(uri) {
    const virgula = uri.indexOf(',');
    if (!/^data:/i.test(uri) || virgula < 0) return null;
    const cabecalho = uri.slice(5, virgula).split(';').map(p => p.trim().toLowerCase());
    const mime = cabecalho[0] || 'application/octet-stream';
    const corpo = uri.slice(virgula + 1);
    try {
        if (cabecalho.includes('base64')) {
            const bin = atob(corpo.replace(/\s+/g, ''));
            const bytes = new Uint8Array(bin.length);
            for (let i = 0; i < bin.length; i++) bytes[i] = bin.charCodeAt(i);
            return { mime, bytes };
        }
        return { mime, bytes: new TextEncoder().encode(decodeURIComponent(corpo)) };
    } catch {
        return null;
    }
}

/**
 * Troca as mídias data: do resultado de montarDadosApp() por caminhos de arquivo.
 * Altera [dados] e devolve os arquivos a gravar em assets/ (caminho → bytes). Uma mídia
 * data: que não pode ser decodificada é removida (fica como mídia ausente no app).
 * @param {{ entradas: Array<object> }} dados
 * @returns {Map<string, Uint8Array>}
 */
export function separarMidiasEmbutidas(dados) {
    const arquivos = new Map();
    const caminhoDe = (valor) => {
        if (typeof valor !== 'string' || !/^data:/i.test(valor)) return valor;
        const decodificado = decodificarDataUri(valor);
        if (!decodificado) return '';
        const [tipo] = decodificado.mime.split('/');
        const pasta = PASTA_POR_TIPO[tipo] || 'midia';
        const ext = EXTENSAO_POR_MIME[decodificado.mime] || decodificado.mime.split('/')[1]?.replace(/[^a-z0-9]/g, '') || 'bin';
        const caminho = `${pasta}/embutido_${hashTexto(valor)}.${ext}`;
        if (!arquivos.has(caminho)) arquivos.set(caminho, decodificado.bytes);
        return caminho;
    };
    for (const e of lista(dados && dados.entradas)) {
        for (const p of lista(e.pronuncias)) p.arquivo = caminhoDe(p.arquivo);
        e.pronuncias = lista(e.pronuncias).filter(p => p.arquivo);
        for (const a of lista(e.acepcoes)) {
            for (const x of lista(a.exemplos)) {
                x.audios = lista(x.audios).map(caminhoDe).filter(Boolean);
                x.audio = caminhoDe(x.audio) || '';
            }
            for (const i of lista(a.imagens)) i.arquivo = caminhoDe(i.arquivo);
            a.imagens = lista(a.imagens).filter(i => i.arquivo);
            a.videos = lista(a.videos).map(caminhoDe).filter(Boolean);
            for (const t of lista(a.textos)) {
                for (const f of lista(t.frases)) f.audio = caminhoDe(f.audio) || '';
            }
        }
    }
    return arquivos;
}

// Variáveis CSS do tema do projeto (coletarTemaExportacao em index.html) → nomes do config.json
const CORES = {
    primaria: '--cor-primaria',
    primariaHover: '--cor-primaria-hover',
    primariaClara: '--cor-primaria-light',
    contraste: '--cor-primaria-contraste',
    fundo: '--cor-fundo',
    fundo2: '--cor-fundo-2',
    superficie: '--cor-superficie',
    superficie2: '--cor-superficie-2',
    texto: '--cor-texto',
    textoSecundario: '--cor-texto-secundario',
    borda: '--cor-borda',
    bordaForte: '--cor-borda-forte',
    acento: '--cor-acento',
    acentoForte: '--cor-acento-forte',
    acentoClaro: '--cor-acento-light',
    perigo: '--cor-perigo',
};

function converterCores(vars) {
    const cores = {};
    if (!vars) return cores;
    for (const [nome, variavel] of Object.entries(CORES)) {
        const valor = texto(vars[variavel]);
        if (/^(#([0-9a-f]{3}|[0-9a-f]{6})|rgba?\([\d.,\s%]+\))$/i.test(valor)) cores[nome] = valor;
    }
    return cores;
}

/**
 * Citação do próprio dicionário, separada em partes para o título poder ser destacado no HTML:
 * "AUTORES. Título. Versão X. Local: Editor, Ano. Disponível em: link". Trechos vazios são omitidos.
 * Sem "Citacao-autores" no configuracao.txt, usa os autores dos metadados.
 * @returns {{ autores: string, titulo: string, complemento: string }}
 */
export function montarPartesCitacao(meta = {}) {
    const citacao = meta.citacao || {};
    const local = texto(citacao.local);
    const editor = texto(citacao.editor);
    const link = texto(citacao.link);
    const versao = texto(meta.versao);
    const publicacao = [[local, editor].filter(Boolean).join(': '), texto(meta.ano)].filter(Boolean).join(', ');
    return {
        autores: (texto(citacao.autores) || texto(meta.autor)).replace(/\.+$/, ''),
        titulo: texto(meta.tituloHtml) || 'Dicionário',
        complemento: [versao && `Versão ${versao}.`, publicacao && `${publicacao}.`, link && `Disponível em: ${link}`]
            .filter(Boolean).join(' '),
    };
}

/**
 * Licença como a janela "Licença" do HTML (exportadorHtmlCards.js): texto integral (modo
 * "arquivo") ou link, com sigla e nome quando é uma licença conhecida. Sem os dois, o app
 * esconde a janela.
 */
function montarLicenca(meta) {
    const modo = texto(meta.licencaModo);
    const textoLic = texto(meta.licencaTexto);
    const url = texto(meta.licencaUrl);
    const base = { modo, texto: '', url: '', rotulo: '', nome: '', nomeArquivo: texto(meta.nomeArquivoLicenca) || 'licenca.txt' };
    if (modo === 'arquivo' || (!modo && textoLic)) return { ...base, modo: 'arquivo', texto: textoLic };
    if ((modo === 'link' || (!modo && url)) && url) {
        const conhecida = identificarLicenca(url);
        return { ...base, modo: 'link', url, rotulo: conhecida ? conhecida.rotulo : '', nome: conhecida ? conhecida.nome : '' };
    }
    return base;
}

/**
 * @param {{ tituloHtml?: string, autor?: string, versao?: string, ano?: string, introHtml?: string,
 *           referencia?: string, citacao?: { autores?: string, local?: string, editor?: string, link?: string },
 *           tema?: { light?: object, dark?: object } }} meta - coletarMetadadosExportacao()
 */
export function montarConfigApp(meta = {}) {
    const nome = texto(meta.tituloHtml) || 'Dicionário';
    const autor = texto(meta.autor);
    const versaoApp = texto(meta.versao);
    const ano = texto(meta.ano);
    const { autores, titulo, complemento } = montarPartesCitacao(meta);

    let referencias = [];
    if (Array.isArray(meta.referenciasTexto) && meta.referenciasTexto.length > 0) {
        referencias = meta.referenciasTexto;
    } else if (meta.bibliografiaBib) {
        try {
            referencias = renderizarReferenciasAbnt(meta.bibliografiaBib, 'texto');
        } catch (e) {
            console.warn('⚠️ Falha ao renderizar referências ABNT para app Android:', e);
        }
    }

    const citacaoLivre = texto(meta.referencia);
    const citacaoPadrao = [autores && `${autores}.`, `${titulo}.`, complemento].filter(Boolean).join(' ');
    // Mesmos textos das janelas "Como citar" e "Referências" do HTML (título da citação em
    // negrito; referências ABNT com itálico), para o app mostrar igual
    const citacaoHtml = citacaoLivre
        ? escapar(citacaoLivre).replace(/\r?\n/g, '<br>')
        : [autores && `${escapar(autores)}.`, `<strong>${escapar(titulo)}</strong>.`, escapar(complemento)].filter(Boolean).join(' ');
    let referenciasHtml = texto(meta.referenciasHtml);
    if (!referenciasHtml && meta.bibliografiaBib) {
        try {
            referenciasHtml = renderizarReferenciasAbnt(meta.bibliografiaBib, 'html');
        } catch (e) {
            console.warn('⚠️ Falha ao renderizar referências ABNT em HTML para app Android:', e);
        }
    }

    return {
        versao: VERSAO_DADOS_APP,
        nome,
        autor,
        versaoApp,
        ano,
        introducao: texto(meta.introHtml),
        referencias,
        licenca: montarLicenca(meta),
        citacao: citacaoLivre || citacaoPadrao,
        citacaoHtml,
        referenciasHtml,
        ordemCategorias: lista(meta.ordemCategorias).map(texto).filter(Boolean),
        ordemLetras: lista(meta.ordemLetras).map(texto).filter(Boolean),
        tema: {
            claro: converterCores(meta.tema && meta.tema.light),
            escuro: converterCores(meta.tema && meta.tema.dark),
        },
    };
}
