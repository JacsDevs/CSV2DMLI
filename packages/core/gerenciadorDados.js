import SistemaArquivosVirtual from './sistemaArquivosVirtual.js';
import CarregadorCsv from './carregadorCsv.js';
import ConstrutorBancoDados from './construtorBancoDados.js';
import { buscaFuzzy } from './helpers.js';
import { renderizarReferenciasAbnt } from './bibliografiaAbnt.js';
import { identificarLicenca } from './licencas.js';
import { interpretarTiposRelacao, linhasTipoRelacao, TIPOS_SUGERIDOS } from './relacoes.js';

/**
 * Gerencia o carregamento e o armazenamento de todos os dados da aplicação,
 * orquestrando os componentes do núcleo conforme a arquitetura modular.
 */
export default class GerenciadorDados {
    constructor(configurador) {
        if (!configurador) {
            throw new Error("GerenciadorDados requer uma instância de Configurador válida.");
        }
        this.configurador = configurador;

        // Instancia os componentes do núcleo
        this.vfs = new SistemaArquivosVirtual(this.configurador);
        this.carregadorCsv = new CarregadorCsv();
        this.construtorDB = new ConstrutorBancoDados(this.vfs, this.configurador);

        this.dadosPlanilha = [];
        this.colunasPlanilha = [];
        this._bancoConstruido = null;
        
        // Propriedades extras legadas/customizadas (vindos de arquivos de texto separados)
        this.introHtml = '';
        this.introPdf = '';
        this.referencia = '';
        this.bibliografiaBib = '';
        this.nomeArquivoBib = 'bibliografia.bib';
        this.licencaModo = '';
        this.licencaTexto = '';
        this.nomeArquivoLicenca = 'licenca.txt';
        this.licencaUrl = '';
        this.alfabetoCustomizado = '';
        // Tipos de relação entre entradas: os sugeridos + os das linhas "Tipo de relacao" do
        // configuracao.txt (ver relacoes.js)
        this.relacoesConfiguracao = ''; // só as linhas "Tipo de relacao = …" do configuracao.txt
        this.tiposRelacao = TIPOS_SUGERIDOS.map(t => ({ ...t }));
        this.avisosRelacoes = [];
        // Ícone do app (launcher Android e ficha da Play Store): quadrado, 512×512
        this.icone = { dataUrl: null, bytes: null, nome: null };
        // Logo do projeto (cabeçalho do HTML e dos apps): proporção livre
        this.logo = { dataUrl: null, bytes: null, nome: null, original: null, recorte: null };

        // Opções
        this.silenciarAvisosMidia = false;

        console.log('🗃️ Gerenciador de Dados inicializado (Arquitetura Modular).');
    }

    async inicializar() {
        await this.vfs.carregarDoBanco();
        await this.carregadorCsv.init();
        // Futuramente, pode carregar dados do cache aqui
    }

    get bancoDados() {
        return this._bancoConstruido;
    }

    /**
     * Carrega e processa o arquivo CSV da planilha.
     * @param {File} arquivo - O arquivo .csv a ser processado.
     * @returns {Promise<void>}
     */
    async carregarPlanilha(arquivo) {
        console.log(`📄 Processando planilha via CarregadorCsv: ${arquivo.name}`);
        const resultado = await this.carregadorCsv.processarCSV(arquivo);

        // Normaliza os dados crus (flat) para o formato aninhado do Editor
        this.dadosPlanilha = resultado.dados.map((linhaCrua, index) => {
            // Resolve aliases de coluna (ex.: ARQUIVO_SONORO -> ARQUIVO_ENTRADA) a partir do config.json
            const linhaMesclada = this.configurador.resolverAliasColuna(linhaCrua);
            const imagens = [];
            if (linhaMesclada.IMAGEM || linhaMesclada.LEGENDA_IMAGEM) {
                const imgsRaw = (linhaMesclada.IMAGEM || '').split('|').map(v=>v.trim());
                const legsRaw = (linhaMesclada.LEGENDA_IMAGEM || '').split('|').map(v=>v.trim());
                const maxLen = Math.max(imgsRaw.length, legsRaw.length);
                for(let i = 0; i < maxLen; i++) {
                    if (imgsRaw[i] || legsRaw[i]) {
                        imagens.push({
                            img: imgsRaw[i] ? imgsRaw[i].split('/').pop().split('\\').pop() : '',
                            leg: legsRaw[i] || ''
                        });
                    }
                }
            }
            for(let i=1; i<=10; i++) {
                if (linhaMesclada[`IMAGEM_${i}`] || linhaMesclada[`LEGENDA_${i}`]) {
                    const imgRaw = linhaMesclada[`IMAGEM_${i}`] || '';
                    imagens.push({
                        img: imgRaw ? imgRaw.split('/').pop().split('\\').pop() : '',
                        leg: linhaMesclada[`LEGENDA_${i}`] || ''
                    });
                }
            }
            
            const exemplos = [];
            if (linhaMesclada.ARQUIVO_SONORO_EXEMPLO || linhaMesclada.TRANSCRICAO_EXEMPLO || linhaMesclada.TRADUCAO_EXEMPLO) {
                const exAudioRaw = (linhaMesclada.ARQUIVO_SONORO_EXEMPLO || '').split('|').map(v=>v.trim());
                const exTransRaw = (linhaMesclada.TRANSCRICAO_EXEMPLO || '').split('|').map(v=>v.trim());
                const exTradRaw = (linhaMesclada.TRADUCAO_EXEMPLO || '').split('|').map(v=>v.trim());
                const maxLen = Math.max(exAudioRaw.length, exTransRaw.length, exTradRaw.length);
                for(let i = 0; i < maxLen; i++) {
                    if (exAudioRaw[i] || exTransRaw[i] || exTradRaw[i]) {
                        exemplos.push({
                            audio: exAudioRaw[i] || '',
                            trans: exTransRaw[i] || '',
                            trad: exTradRaw[i] || ''
                        });
                    }
                }
            }
            for(let i=1; i<=10; i++) {
                if (linhaMesclada[`EX_${i}_TRANS`] || linhaMesclada[`EX_${i}_TRAD`] || linhaMesclada[`EX_${i}_AUDIO`]) {
                    exemplos.push({
                        audio: linhaMesclada[`EX_${i}_AUDIO`] || '',
                        trans: linhaMesclada[`EX_${i}_TRANS`] || '',
                        trad: linhaMesclada[`EX_${i}_TRAD`] || ''
                    });
                }
            }
            
            const variacoes = [];
            // Verifica o formato com pipe
            if (linhaMesclada.ITEM_LEXICAL && linhaMesclada.ITEM_LEXICAL.includes('|')) {
                const vi = (linhaMesclada.ITEM_LEXICAL || '').split('|').map(v=>v.trim());
                const va = (linhaMesclada.ARQUIVO_ENTRADA || '').split('|').map(v=>v.trim());
                const vf = (linhaMesclada.TRANSCRICAO_FONEMICA || '').split('|').map(v=>v.trim());
                const vt = (linhaMesclada.TRANSCRICAO_FONETICA || '').split('|').map(v=>v.trim());
                const lenV = Math.max(vi.length, va.length, vf.length, vt.length);
                for (let i = 0; i < lenV; i++) {
                    variacoes.push({ item: vi[i] || '', audio: va[i] || '', fone: vf[i] || '', fonet: vt[i] || '' });
                }
            } else {
                // Formato de colunas (VAR_1_ITEM) ou item unico
                variacoes.push({
                    item: linhaMesclada.ITEM_LEXICAL || '',
                    audio: linhaMesclada.ARQUIVO_ENTRADA || '',
                    fone: linhaMesclada.TRANSCRICAO_FONEMICA || '',
                    fonet: linhaMesclada.TRANSCRICAO_FONETICA || ''
                });
                for(let i=1; i<=10; i++) {
                    if (linhaMesclada[`VAR_${i}_ITEM`] || linhaMesclada[`VAR_${i}_AUDIO`] || linhaMesclada[`VAR_${i}_FONE`] || linhaMesclada[`VAR_${i}_FONET`]) {
                        variacoes.push({
                            item: linhaMesclada[`VAR_${i}_ITEM`] || '',
                            audio: linhaMesclada[`VAR_${i}_AUDIO`] || '',
                            fone: linhaMesclada[`VAR_${i}_FONE`] || '',
                            fonet: linhaMesclada[`VAR_${i}_FONET`] || ''
                        });
                    }
                }
            }
            
            // Remove variações vazias
            const variacoesFiltradas = variacoes.filter(v => v.item || v.audio || v.fone || v.fonet);

            const linhaNormalizada = {
                indice: index,
                camposBasicos: {
                    // ID fixo da linha (coluna ID), usado pelas relações em ITENS_RELACIONADOS
                    ID: String(linhaMesclada.ID || '').trim(),
                    CLASSE_GRAMATICAL: linhaMesclada.CLASSE_GRAMATICAL || '',
                    CAMPO_SEMANTICO: linhaMesclada.CAMPO_SEMANTICO || '',
                    SUB_CAMPO_SEMANTICO: linhaMesclada.SUB_CAMPO_SEMANTICO || '',
                    SUB_CAMPO_SEMANTICO_1: linhaMesclada.SUB_CAMPO_SEMANTICO_1 || '',
                    SUB_CAMPO_SEMANTICO_2: linhaMesclada.SUB_CAMPO_SEMANTICO_2 || '',
                    SUB_CAMPO_SEMANTICO_3: linhaMesclada.SUB_CAMPO_SEMANTICO_3 || '',
                    SUB_CAMPO_SEMANTICO_4: linhaMesclada.SUB_CAMPO_SEMANTICO_4 || '',
                    SUB_CAMPO_SEMANTICO_5: linhaMesclada.SUB_CAMPO_SEMANTICO_5 || '',
                    SUB_CAMPO_SEMANTICO_6: linhaMesclada.SUB_CAMPO_SEMANTICO_6 || '',
                    TEXTO: linhaMesclada.TEXTO || '',
                    TITULO_TEXTO: linhaMesclada.TITULO_TEXTO || '',
                    TRADUCAO_SIGNIFICADO: linhaMesclada.TRADUCAO_SIGNIFICADO || '',
                    ITENS_RELACIONADOS: linhaMesclada.ITENS_RELACIONADOS || '',
                    DESCRICAO_ENTRADA: linhaMesclada.DESCRICAO_ENTRADA || '',
                    DESCRICAO_ENTRADA_ORIGINAL: linhaMesclada.DESCRICAO_ENTRADA_ORIGINAL !== undefined ? linhaMesclada.DESCRICAO_ENTRADA_ORIGINAL : undefined,
                    DESCRICAO: linhaMesclada.DESCRICAO || '',
                    DESCRICAO_ORIGINAL: linhaMesclada.DESCRICAO_ORIGINAL !== undefined ? linhaMesclada.DESCRICAO_ORIGINAL : undefined,
                    ARQUIVO_VIDEO: linhaMesclada.ARQUIVO_VIDEO || '',
                    METADADOS_EXTRAS: linhaMesclada.METADADOS_EXTRAS || {}
                },
                variacoes: variacoesFiltradas,
                exemplos,
                imagens
            };
            
            const mapeamentoColunas = this.configurador.getMapeamentoColunas();
            const colunasConhecidas = Object.entries(mapeamentoColunas).flatMap(([canonico, aliasOuLista]) => {
                const aliases = Array.isArray(aliasOuLista) ? aliasOuLista : [aliasOuLista];
                return [canonico, ...aliases];
            });
            const extras = [];
            const extrasEntrada = [];
            Object.keys(linhaMesclada).forEach(col => {
                if (col.startsWith('#')) return;
                if (colunasConhecidas.includes(col)) return;
                if (col.match(/^VAR_\d+/)) return;
                if (col.match(/^EX_\d+/)) return;
                if (col.match(/^IMAGEM_\d+/)) return;
                if (col.match(/^LEGENDA_\d+/)) return;
                
                const val = linhaMesclada[col];
                if (val !== undefined && val !== null && String(val).trim() !== '') {
                    if (col.startsWith('EXTRA_ENTRADA_')) {
                        extrasEntrada.push({ chave: col.replace('EXTRA_ENTRADA_', ''), valor: String(val).trim() });
                    } else {
                        extras.push({ chave: col, valor: String(val).trim() });
                    }
                }
            });
            linhaNormalizada.extras = extras;
            linhaNormalizada.extrasEntrada = extrasEntrada;

            return linhaNormalizada;
        });

        this.colunasPlanilha = resultado.colunas;
        
        console.log(`✅ Planilha carregada e normalizada: ${this.dadosPlanilha.length} linhas.`);
        this._reconstruirBanco();
    }

    /**
     * Carrega o arquivo JSON de textos e o transforma em um mapa para acesso rápido.
     * @param {File} arquivo - O arquivo textos.json.
     * @returns {Promise<void>}
     */
    carregarTextos(arquivo) {
        return new Promise((resolve, reject) => {
            const reader = new FileReader();
            reader.onload = (e) => {
                try {
                    const json = JSON.parse(e.target.result);
                    this.adicionarTextosEstruturados(json);
                    resolve();
                } catch (err) {
                    console.error(`❌ Erro no formato do textos.json: ${err.message}`);
                    reject(err);
                }
            };
            reader.onerror = (err) => reject(err);
            reader.readAsText(arquivo);
        });
    }

    /**
     * Processa os textos estruturados do JSON e os envia ao Sistema de Arquivos Virtual.
     * É chamada tanto por carregarTextos() avulso quanto pelo CarregadorPasta.
     * @param {object} json - O conteúdo parseado do arquivo textos.json
     */
    adicionarTextosEstruturados(json) {
        const textosMap = {};
        const textosArray = json.textos || (Array.isArray(json) ? json : Object.values(json));

        // Mapeia os textos pela chave 'titulo_base' para busca rápida O(1)
        if (Array.isArray(textosArray)) {
            textosArray.forEach(texto => {
                if (texto.titulo_base) {
                    textosMap[texto.titulo_base] = texto;
                }
            });
        } else {
            Object.assign(textosMap, textosArray);
        }

        // Envia para a memória do VFS
        if (typeof this.vfs.adicionarTextosEstruturados === 'function') {
            this.vfs.adicionarTextosEstruturados(textosMap);
        } else {
            this.vfs.textos = textosMap;
        }
        
        console.log(`📝 ${Object.keys(textosMap).length} textos estruturados mapeados e enviados ao VFS.`);
        this._reconstruirBanco();
    }

    /**
     * Adiciona arquivos de mídia (áudio, imagem, vídeo) ao sistema.
     * @param {FileList} arquivos - A lista de arquivos a serem adicionados.
     */
    adicionarMidias(arquivos) {
        console.log(`📥 Adicionando ${arquivos.length} arquivos de mídia...`);
        if (!arquivos || arquivos.length === 0) return;

        Array.from(arquivos).forEach(arquivo => {
            const nomeArquivo = arquivo.name || '';
            const extensao = nomeArquivo.split('.').pop().toLowerCase();
            const tipoMime = arquivo.type || '';
            
            if (tipoMime.startsWith('audio/') || this.configurador.isExtensaoValida('audio', extensao)) {
                this.vfs.adicionarArquivos('audio', [arquivo]);
            } else if (tipoMime.startsWith('image/') || this.configurador.isExtensaoValida('imagem', extensao)) {
                this.vfs.adicionarArquivos('imagem', [arquivo]);
            } else if (tipoMime.startsWith('video/') || this.configurador.isExtensaoValida('video', extensao)) {
                this.vfs.adicionarArquivos('video', [arquivo]);
            }
        });
        
        this._reconstruirBanco();
    }

    setIntroHtml(conteudo) { this.introHtml = conteudo; }
    setIntroPdf(conteudo) { this.introPdf = conteudo; }
    setReferencia(conteudo) { this.referencia = conteudo; }
    setBibliografiaBib(conteudo, nomeArquivo = 'bibliografia.bib') {
        this.bibliografiaBib = conteudo || '';
        this.nomeArquivoBib = nomeArquivo || 'bibliografia.bib';
    }
    setLicencaTexto(conteudo, nomeArquivo = 'licenca.txt') {
        const textoLimpo = (conteudo || '').trim();
        if (!textoLimpo) {
            this.limparLicenca();
            return;
        }
        // Se for um arquivo de texto de linha única contendo exclusivamente uma URL web
        // ou uma tag de licença conhecida ("CC BY 4.0"), assume modo link
        if (!textoLimpo.includes('\n') && (/^https?:\/\/\S+$/i.test(textoLimpo) || identificarLicenca(textoLimpo))) {
            this.setLicencaUrl(textoLimpo);
            return;
        }
        this.licencaModo = 'arquivo';
        this.licencaTexto = conteudo;
        this.nomeArquivoLicenca = nomeArquivo || 'licenca.txt';
        this.licencaUrl = '';
    }
    setLicencaUrl(url) {
        const urlLimpa = (url || '').trim();
        if (!urlLimpa) {
            this.limparLicenca();
            return;
        }
        // Tag de licença conhecida ("CC BY-SA 4.0") vira a URL oficial
        const conhecida = /^https?:\/\//i.test(urlLimpa) ? null : identificarLicenca(urlLimpa);
        this.licencaModo = 'link';
        this.licencaUrl = conhecida ? conhecida.url : urlLimpa;
        this.licencaTexto = '';
        this.nomeArquivoLicenca = 'licenca.txt';
    }
    limparLicenca() {
        this.licencaModo = '';
        this.licencaTexto = '';
        this.licencaUrl = '';
        this.nomeArquivoLicenca = 'licenca.txt';
    }
    obterReferenciasAbnt(formato = 'html') {
        return renderizarReferenciasAbnt(this.bibliografiaBib, formato);
    }
    setAlfabetoCustomizado(conteudo) { this.alfabetoCustomizado = conteudo; }
    /**
     * configuracao.txt: guarda só as linhas "Tipo de relacao" (vão para o projeto.json) e recalcula os
     * tipos. Os avisos citam as linhas do arquivo recebido. Devolve os avisos de linhas inválidas.
     */
    setRelacoesConfiguracao(configuracaoTxt) {
        this.relacoesConfiguracao = linhasTipoRelacao(configuracaoTxt).map(l => `Tipo de relacao = ${l.valor}`).join('\n');
        const { tipos, avisos } = interpretarTiposRelacao(configuracaoTxt || '');
        this.tiposRelacao = tipos;
        avisos.forEach(a => console.warn(`⚠️ ${a}`));
        return avisos;
    }
    setMetadados(metadados) {
        if(this.configurador && this.configurador.mesclarConfigLocal) {
            this.configurador.mesclarConfigLocal({ metadados });
        }
    }

    /**
     * Define o ícone do aplicativo (launcher/Play Store) a partir de um arquivo de imagem.
     * Usado apenas pelo auto-detect de icone.png na importação de pasta —
     * fluxos manuais (pickers da UI) passam pelo editor de recorte e chamam
     * definirIconeProcessado() em vez deste método.
     * @param {File} arquivo - Imagem do ícone (ex: icone.png).
     */
    async setIcone(arquivo) {
        const dataUrl = await this._lerArquivoComoDataURL(arquivo);
        const buf = await arquivo.arrayBuffer();
        this.icone = { dataUrl, bytes: Array.from(new Uint8Array(buf)), nome: arquivo.name };
    }

    /**
     * Define o ícone a partir de bytes já processados pelo editor de recorte
     * (packages/ui/editorIcone.js) — evita reler o arquivo via FileReader.
     * @param {{ bytes: Uint8Array, dataUrl: string, nome: string }} icone
     */
    definirIconeProcessado({ bytes, dataUrl, nome }) {
        this.icone = { dataUrl, bytes: Array.from(bytes), nome };
    }

    removerIcone() {
        this.icone = { dataUrl: null, bytes: null, nome: null };
    }

    /**
     * Define o logo do projeto (cabeçalho), já processado por processarLogo()
     * (packages/core/iconeUtil.js) — mantém a proporção original da imagem.
     * `original` (Blob) e `recorte` permitem reabrir o editor de logo sem perda.
     * @param {{ bytes: Uint8Array, dataUrl: string, nome: string, original?: Blob, recorte?: object|null }} logo
     */
    definirLogo({ bytes, dataUrl, nome, original = null, recorte = null }) {
        this.logo = { dataUrl, bytes: Array.from(bytes), nome, original, recorte };
    }

    removerLogo() {
        this.logo = { dataUrl: null, bytes: null, nome: null, original: null, recorte: null };
    }

    /**
     * Imagem do cabeçalho: o logo, ou o ícone do app quando não houver logo
     * (projetos anteriores à separação só tinham o icone.png).
     * @returns {string|null} data: URL
     */
    getImagemCabecalho() {
        return this.logo.dataUrl || this.icone.dataUrl || null;
    }

    _lerArquivoComoDataURL(arquivo) {
        return new Promise((resolve, reject) => {
            const reader = new FileReader();
            reader.onload = () => resolve(reader.result);
            reader.onerror = reject;
            reader.readAsDataURL(arquivo);
        });
    }

    _reconstruirBanco() {
        if (this.dadosPlanilha && this.dadosPlanilha.length > 0) {
            this._bancoConstruido = this.construtorDB.normalizarDados(this.dadosPlanilha, this.silenciarAvisosMidia);
            this.avisosRelacoes = this._bancoConstruido.metadados.avisosRelacoes || [];
        }
    }

    /**
     * Retorna o objeto contendo os mapas de mídias, garantindo compatibilidade.
     */
    getPastasMidia() {
        return { audio: this.vfs.audio, imagem: this.vfs.imagem, video: this.vfs.video };
    }

    carregarPastaVirtual(tipo, arquivos) {
        if (!this.vfs || !arquivos || arquivos.length === 0) return Promise.resolve(0);
        const arquivosFiltrados = arquivos.filter(arquivo => {
            const ext = arquivo.name.split('.').pop().toLowerCase();
            return this.configurador.isExtensaoValida(tipo, ext);
        });
        if (arquivosFiltrados.length > 0) {
            this.vfs.adicionarArquivos(tipo, arquivosFiltrados);
            this._reconstruirBanco();
        }
        return Promise.resolve(arquivosFiltrados.length);
    }

    async carregarProjeto(arquivo) {
        const texto = await this._lerArquivoComoTexto(arquivo);
        const projeto = JSON.parse(texto);
        if (projeto.dadosPlanilha) {
            this.dadosPlanilha = projeto.dadosPlanilha;
            this.colunasPlanilha = projeto.colunasPlanilha || [];
        }
        if (projeto.textosExtra) this.vfs.textosExtra = projeto.textosExtra;
        if (projeto.introHtml) this.introHtml = projeto.introHtml;
        if (projeto.introPdf) this.introPdf = projeto.introPdf;
        if (projeto.referencia) this.referencia = projeto.referencia;
        if (projeto.bibliografiaBib) this.bibliografiaBib = projeto.bibliografiaBib;
        if (projeto.nomeArquivoBib) this.nomeArquivoBib = projeto.nomeArquivoBib;
        if (projeto.licencaModo) this.licencaModo = projeto.licencaModo;
        if (projeto.licencaTexto) this.licencaTexto = projeto.licencaTexto;
        if (projeto.nomeArquivoLicenca) this.nomeArquivoLicenca = projeto.nomeArquivoLicenca;
        if (projeto.licencaUrl) this.licencaUrl = projeto.licencaUrl;
        if (projeto.alfabetoCustomizado) this.alfabetoCustomizado = projeto.alfabetoCustomizado;
        if (projeto.relacoesConfiguracao) this.setRelacoesConfiguracao(projeto.relacoesConfiguracao);
        if (projeto.citacao) this.configurador.mesclarConfigLocal({ metadados: { citacao: projeto.citacao } });
        this._reconstruirBanco();
        console.log('📦 Projeto restaurado de projeto.json');
    }

    _lerArquivoComoTexto(arquivo) {
        return new Promise((resolve, reject) => {
            const reader = new FileReader();
            reader.onload = () => resolve(reader.result);
            reader.onerror = reject;
            reader.readAsText(arquivo, 'UTF-8');
        });
    }

    limpar() {
        // Opções
        this.silenciarAvisosMidia = false;
        
        // Estado
        this.dadosPlanilha = [];
        this.colunasPlanilha = [];
        this._bancoConstruido = null;
        this.icone = { dataUrl: null, bytes: null, nome: null };
        this.logo = { dataUrl: null, bytes: null, nome: null, original: null, recorte: null };
        this.referencia = '';
        this.bibliografiaBib = '';
        this.nomeArquivoBib = 'bibliografia.bib';
        this.licencaModo = '';
        this.licencaTexto = '';
        this.nomeArquivoLicenca = 'licenca.txt';
        this.licencaUrl = '';
        this.alfabetoCustomizado = '';
        this.setRelacoesConfiguracao('');
        this.vfs.limpar();
        console.log('🧹 Dados limpos com sucesso.');
    }

    async exportar(tipo) {
        if (tipo === 'csv') {
            if (!this.carregadorCsv.papa || this.dadosPlanilha.length === 0) return null;
            
            // Re-empacota a árvore de volta para linhas planas
            const dadosPlanos = this.dadosPlanilha.map(item => {
                const cb = item.camposBasicos || {};
                const vars = item.variacoes || [];
                const exs = item.exemplos || [];
                const imgs = item.imagens || [];
                
                const linhaPlana = {
                    ID: cb.ID || '',
                    ITEM_LEXICAL: vars.map(v => v.item || '').join(' | '),
                    CLASSE_GRAMATICAL: cb.CLASSE_GRAMATICAL || '',
                    CAMPO_SEMANTICO: cb.CAMPO_SEMANTICO || '',
                    SUB_CAMPO_SEMANTICO: cb.SUB_CAMPO_SEMANTICO || '',
                    SUB_CAMPO_SEMANTICO_1: cb.SUB_CAMPO_SEMANTICO_1 || '',
                    SUB_CAMPO_SEMANTICO_2: cb.SUB_CAMPO_SEMANTICO_2 || '',
                    SUB_CAMPO_SEMANTICO_3: cb.SUB_CAMPO_SEMANTICO_3 || '',
                    SUB_CAMPO_SEMANTICO_4: cb.SUB_CAMPO_SEMANTICO_4 || '',
                    SUB_CAMPO_SEMANTICO_5: cb.SUB_CAMPO_SEMANTICO_5 || '',
                    SUB_CAMPO_SEMANTICO_6: cb.SUB_CAMPO_SEMANTICO_6 || '',
                    ARQUIVO_ENTRADA: vars.map(v => v.audio || '').join(' | '),
                    TRANSCRICAO_FONEMICA: vars.map(v => v.fone || '').join(' | '),
                    TRANSCRICAO_FONETICA: vars.map(v => v.fonet || '').join(' | '),
                    TRADUCAO_SIGNIFICADO: cb.TRADUCAO_SIGNIFICADO || '',
                    ITENS_RELACIONADOS: cb.ITENS_RELACIONADOS || '',
                    DESCRICAO: cb.DESCRICAO || '',
                    ARQUIVO_SONORO_EXEMPLO: exs.map(e => e.audio || '').join(' | '),
                    TRANSCRICAO_EXEMPLO: exs.map(e => e.trans || '').join(' | '),
                    TRADUCAO_EXEMPLO: exs.map(e => e.trad || '').join(' | '),
                    IMAGEM: imgs.map(i => i.img || '').join(' | '),
                    LEGENDA_IMAGEM: imgs.map(i => i.leg || '').join(' | '),
                    ARQUIVO_VIDEO: cb.ARQUIVO_VIDEO || '',
                    TEXTO: cb.TEXTO || '',
                    TITULO_TEXTO: cb.TITULO_TEXTO || ''
                };
                return linhaPlana;
            });
            
            return this.carregadorCsv.papa.unparse(dadosPlanos);
        } else if (tipo === 'projeto') {
            const projeto = {
                dadosPlanilha: this.dadosPlanilha,
                colunasPlanilha: this.colunasPlanilha,
                textosExtra: this.vfs.textosExtra,
                introHtml: this.introHtml,
                introPdf: this.introPdf,
                referencia: this.referencia,
                bibliografiaBib: this.bibliografiaBib,
                nomeArquivoBib: this.nomeArquivoBib,
                licencaModo: this.licencaModo,
                licencaTexto: this.licencaTexto,
                nomeArquivoLicenca: this.nomeArquivoLicenca,
                licencaUrl: this.licencaUrl,
                alfabetoCustomizado: this.alfabetoCustomizado,
                relacoesConfiguracao: this.relacoesConfiguracao,
                citacao: this.configurador.getConfig().metadados?.citacao,
                geradoEm: new Date().toISOString()
            };
            return JSON.stringify(projeto, null, 2);
        }
        return null;
    }

    obterEstatisticas() {
        const b = this._bancoConstruido;
        const categoriasSet = new Set();
        if (b) {
            Object.values(b.entradas).forEach(e => {
                if (e.CAMPO_SEMANTICO) categoriasSet.add(e.CAMPO_SEMANTICO);
            });
        }
        
        return {
            disponivel: this.dadosPlanilha.length > 0,
            entradas: b ? Object.keys(b.entradas).length : 0,
            variacoes: b ? Object.keys(b.variacoes).length : 0,
            significados: b ? Object.keys(b.significados).length : 0,
            colunas: this.colunasPlanilha ? this.colunasPlanilha.length : 0,
            categorias: categoriasSet.size,
            midias: {
                audio: this.vfs.obterContagem('audio'),
                imagem: this.vfs.obterContagem('imagem'),
                video: this.vfs.obterContagem('video')
            }
        };
    }

    obterArvoreOrdenada() {
        if (!this._bancoConstruido) return { arvore: {}, categoriasRaizes: [] };
        
        const arvore = {};
        const categoriasRaizes = new Set();
        
        Object.values(this._bancoConstruido.entradas).forEach(entrada => {
            const cat = entrada.CAMPO_SEMANTICO || 'Geral';
            categoriasRaizes.add(cat);
            if (!arvore[cat]) arvore[cat] = { _entradas: [] };
            
            let nohAtual = arvore[cat];
            if (entrada.SUB_CAMPOS_SEMANTICOS && entrada.SUB_CAMPOS_SEMANTICOS.length > 0) {
                entrada.SUB_CAMPOS_SEMANTICOS.forEach(sub => {
                    const s = sub.trim();
                    if (!s) return;
                    if (!nohAtual[s]) nohAtual[s] = { _entradas: [] };
                    nohAtual = nohAtual[s];
                });
            }
            
            nohAtual._entradas.push(entrada);
        });
        
        let ordemCategorias = Array.from(categoriasRaizes).sort();
        let categoriasAlfabetico = new Set(ordemCategorias);
        
        try {
            const swSemantic = document.getElementById('swSemantic');
            if (swSemantic && !swSemantic.checked) {
                const gridSemantic = document.getElementById('gridSemantic');
                if (gridSemantic) {
                    const ordemDom = [...gridSemantic.querySelectorAll('.sortable-item')].map(item => item.dataset.category);
                    if (ordemDom.length > 0) {
                        ordemCategorias = ordemDom.filter(cat => categoriasRaizes.has(cat));
                        Array.from(categoriasRaizes).forEach(cat => {
                            if (!ordemCategorias.includes(cat)) ordemCategorias.push(cat);
                        });
                    }
                }
            }
            
            const swAlpha = document.getElementById('swAlpha');
            if (swAlpha && !swAlpha.checked) {
                const cbAtivos = [...document.querySelectorAll('#gridAlpha .cat-checkbox:checked')].map(cb => cb.value.trim());
                categoriasAlfabetico = new Set(cbAtivos);
            }
        } catch(e) {
            // Fallback: usa ordem padrão se não houver DOM disponível
        }
        
        const { compararTermos } = this._criarComparadorAlfabetico();
        // A escolha vale para a categoria inteira, inclusive as entradas dos subcampos
        const ordenarNo = (no) => {
            no._entradas.sort(compararTermos);
            Object.keys(no).filter(k => k !== '_entradas').forEach(filho => ordenarNo(no[filho]));
        };
        Object.keys(arvore).forEach(cat => {
            if (categoriasAlfabetico.has(cat)) ordenarNo(arvore[cat]);
        });

        return { arvore, categoriasRaizes: ordemCategorias };
    }

    /**
     * Cria o comparador alfabético e o extrator de letra/dígrafo inicial da língua,
     * respeitando `this.alfabetoCustomizado` (quando definido) ou ordem padrão A–Z.
     */
    _criarComparadorAlfabetico() {
        const stripAccents = (str) => String(str || '').normalize('NFD').replace(/[\u0300-\u036f]/g, '');
        const limparSufixoHomonimo = (str) => String(str || '').replace(/[\u2070\u00B9\u00B2\u00B3\u2074-\u2079]+$/g, '').trim();

        let alfabetoMap = null;
        let rotuloPorToken = new Map();
        let ordemRotulos = [];
        let tokensOrdenados = [];
        let usaAcentosExplicitos = false;

        if (this.alfabetoCustomizado && this.alfabetoCustomizado.trim()) {
            const brutas = this.alfabetoCustomizado.split(',').map(l => l.trim()).filter(Boolean);
            usaAcentosExplicitos = brutas.some(l => stripAccents(l) !== l);
            if (brutas.length > 0) {
                alfabetoMap = new Map();
                brutas.forEach((bruta) => {
                    const chave = (usaAcentosExplicitos ? bruta.normalize('NFC') : stripAccents(bruta)).toLowerCase();
                    if (!chave || alfabetoMap.has(chave)) return;
                    const indice = alfabetoMap.size;
                    const rotulo = bruta.normalize('NFC').toUpperCase();
                    alfabetoMap.set(chave, indice);
                    rotuloPorToken.set(chave, rotulo);
                    ordemRotulos.push(rotulo);
                    tokensOrdenados.push(chave);
                });
                tokensOrdenados.sort((a, b) => b.length - a.length); // casa dígrafos maiores primeiro
            }
        }

        const normalizarParaToken = (s) => (usaAcentosExplicitos ? s.normalize('NFC') : stripAccents(s)).toLowerCase();

        const getCustomOrderArray = (palavra) => {
            const base = limparSufixoHomonimo(palavra);
            const limpa = normalizarParaToken(base);
            const semAcento = stripAccents(base).toLowerCase();
            let i = 0;
            const arr = [];
            while (i < limpa.length) {
                let match = null;
                for (const tok of tokensOrdenados) {
                    if (limpa.startsWith(tok, i)) {
                        match = tok;
                        break;
                    }
                }
                // Se o alfabeto tem vogais nasais explícitas (ex.: ã), uma vogal com acento tônico (ex.: á)
                // que não esteja na lista ainda casa com a vogal base sem acento ('a').
                if (!match && usaAcentosExplicitos) {
                    for (const tok of tokensOrdenados) {
                        if (semAcento.startsWith(tok, i)) {
                            match = tok;
                            break;
                        }
                    }
                }
                if (match) {
                    arr.push(alfabetoMap.get(match));
                    i += match.length;
                } else {
                    const char = semAcento[i] || limpa[i];
                    // Letras fora da lista vêm depois das listadas, em ordem alfabética entre si
                    arr.push(alfabetoMap.has(char) ? alfabetoMap.get(char) : alfabetoMap.size + char.codePointAt(0));
                    i++;
                }
            }
            return arr;
        };

        const compararTermos = (a, b) => {
            const termoA = (a._TERMO_PRINCIPAL || a.TERMO_PARENT || '').trim();
            const termoB = (b._TERMO_PRINCIPAL || b.TERMO_PARENT || '').trim();

            if (alfabetoMap) {
                const arrA = getCustomOrderArray(termoA);
                const arrB = getCustomOrderArray(termoB);

                for (let i = 0; i < Math.min(arrA.length, arrB.length); i++) {
                    if (arrA[i] !== arrB[i]) return arrA[i] - arrB[i];
                }
                if (arrA.length !== arrB.length) return arrA.length - arrB.length;
            }
            return termoA.toLowerCase().localeCompare(termoB.toLowerCase(), 'pt-BR');
        };

        const extrairLetraInicial = (palavra) => {
            let base = limparSufixoHomonimo(palavra).trim();
            if (!base) return '#';

            if (alfabetoMap) {
                const candidatos = [base, base.replace(/^[-*()[\]"'«»“”‘’]+/, '').trim()].filter(Boolean);
                for (const cand of candidatos) {
                    const limpa = normalizarParaToken(cand);
                    const semAcento = stripAccents(cand).toLowerCase();
                    for (const tok of tokensOrdenados) {
                        if (limpa.startsWith(tok)) return rotuloPorToken.get(tok);
                    }
                    if (usaAcentosExplicitos) {
                        for (const tok of tokensOrdenados) {
                            if (semAcento.startsWith(tok)) return rotuloPorToken.get(tok);
                        }
                    }
                }
            }

            const semPontuacao = base.replace(/^[^\p{L}\p{N}]+/u, '');
            const alvo = semPontuacao || base;
            const semAcento = stripAccents(alvo);
            const ch = Array.from(semAcento)[0] || '';
            if (/\p{L}/u.test(ch)) return ch.toUpperCase();
            return '#';
        };

        const compararLetras = (la, lb) => {
            if (la === lb) return 0;
            if (la === '#') return 1;
            if (lb === '#') return -1;
            if (ordemRotulos.length > 0) {
                const ia = ordemRotulos.indexOf(la);
                const ib = ordemRotulos.indexOf(lb);
                if (ia >= 0 && ib >= 0) return ia - ib;
                if (ia >= 0) return -1;
                if (ib >= 0) return 1;
            }
            return la.localeCompare(lb, 'pt-BR');
        };

        return { compararTermos, extrairLetraInicial, compararLetras };
    }

    /**
     * Agrupa e ordena todas as entradas globalmente de A a Z (sem dividir por campo semântico),
     * respeitando o alfabeto customizado e seus dígrafos quando configurado.
     */
    obterEntradasAlfabeticas() {
        if (!this._bancoConstruido) {
            return { gruposLetras: [], ordemGlobal: new Map(), letraPorEntrada: new Map(), ordemLetras: [] };
        }
        const { compararTermos, extrairLetraInicial, compararLetras } = this._criarComparadorAlfabetico();
        const todas = Object.values(this._bancoConstruido.entradas).slice().sort(compararTermos);

        const porLetra = new Map();
        const letraPorEntrada = new Map();
        todas.forEach(entrada => {
            const termo = (entrada._TERMO_PRINCIPAL || entrada.TERMO_PARENT || '').trim();
            const letra = extrairLetraInicial(termo);
            letraPorEntrada.set(entrada, letra);
            if (!porLetra.has(letra)) porLetra.set(letra, []);
            porLetra.get(letra).push(entrada);
        });

        const ordemLetras = Array.from(porLetra.keys()).sort(compararLetras);
        const gruposLetras = [];
        const ordemGlobal = new Map();
        ordemLetras.forEach(letra => {
            const entradas = porLetra.get(letra);
            gruposLetras.push({ letra, entradas });
            entradas.forEach(ent => ordemGlobal.set(ent, ordemGlobal.size));
        });

        return { gruposLetras, ordemGlobal, letraPorEntrada, ordemLetras };
    }

    /**
     * Ordem definida na etapa Estrutura, para os formatos que reordenam ao exibir (site e app):
     * as categorias e a posição de cada entrada no percurso da árvore.
     * @returns {{ categorias: string[], posicoes: Map<object, number> }}
     */
    obterOrdemDicionario() {
        const { arvore, categoriasRaizes } = this.obterArvoreOrdenada();
        const posicoes = new Map();
        const percorrer = (no) => {
            no._entradas.forEach(entrada => posicoes.set(entrada, posicoes.size));
            Object.keys(no).filter(k => k !== '_entradas').forEach(filho => percorrer(no[filho]));
        };
        categoriasRaizes.forEach(cat => percorrer(arvore[cat]));
        return { categorias: categoriasRaizes, posicoes };
    }

    buscarPorTermo(termo, opcoes = { fuzzy: true, global: true }) {
        if (!this._bancoConstruido) return [];
        const termoBusca = termo.trim().toLowerCase();
        
        return Object.values(this._bancoConstruido.entradas).filter(item => {
            let match = false;
            
            // 1. Busca no termo principal e variações
            if (opcoes.fuzzy) {
                match = buscaFuzzy(item._TERMO_PRINCIPAL, termoBusca);
                if (!match && item.VARIACOES_IDS) {
                    for (const vId of item.VARIACOES_IDS) {
                        const v = this._bancoConstruido.variacoes[vId];
                        if (v && buscaFuzzy(v.TRANSCRICAO_ORTOGRAFICA, termoBusca)) {
                            match = true;
                            break;
                        }
                    }
                }
            } else {
                match = item._TERMO_PRINCIPAL && item._TERMO_PRINCIPAL.toLowerCase().includes(termoBusca);
                if (!match && item.VARIACOES_IDS) {
                    for (const vId of item.VARIACOES_IDS) {
                        const v = this._bancoConstruido.variacoes[vId];
                        if (v && v.TRANSCRICAO_ORTOGRAFICA && v.TRANSCRICAO_ORTOGRAFICA.toLowerCase().includes(termoBusca)) {
                            match = true;
                            break;
                        }
                    }
                }
            }

            // 2. Busca Global em Acepções (Significados e Descrições)
            if (!match && opcoes.global && item.ACEPCOES) {
                for (const aId of item.ACEPCOES) {
                    const acep = this._bancoConstruido.significados[aId];
                    if (!acep) continue;
                    
                    if (opcoes.fuzzy) {
                        if (buscaFuzzy(acep.TRADUCAO_SIGNIFICADO, termoBusca) || buscaFuzzy(acep.DESCRICAO, termoBusca)) {
                            match = true; break;
                        }
                    } else {
                        if ((acep.TRADUCAO_SIGNIFICADO && acep.TRADUCAO_SIGNIFICADO.toLowerCase().includes(termoBusca)) ||
                            (acep.DESCRICAO && acep.DESCRICAO.toLowerCase().includes(termoBusca))) {
                            match = true; break;
                        }
                    }
                }
            }
            
            // 3. Filtragem Combinada
            if (match && opcoes.classeGramatical) {
                if (!item.CLASSE_GRAMATICAL || item.CLASSE_GRAMATICAL.toLowerCase() !== opcoes.classeGramatical.toLowerCase()) {
                    match = false;
                }
            }
            if (match && opcoes.campoSemantico) {
                if (!item.CAMPO_SEMANTICO || item.CAMPO_SEMANTICO.toLowerCase() !== opcoes.campoSemantico.toLowerCase()) {
                    match = false;
                }
            }

            return match;
        });
    }
}