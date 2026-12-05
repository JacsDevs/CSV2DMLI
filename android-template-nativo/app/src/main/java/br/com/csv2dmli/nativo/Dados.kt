package br.com.csv2dmli.nativo

import android.content.Context
import org.json.JSONArray
import org.json.JSONObject
import java.text.Normalizer

// Contrato com o gerador (packages/exporters/dadosApp.js), versão 2 (lê também a 1):
//   assets/dados.json   → { versao, entradas: [...] }
//   assets/config.json  → { versao, nome, autor, versaoApp, ano, introducao, referencias,
//                           referenciasHtml, citacao, citacaoHtml, licenca, ordemCategorias,
//                           ordemLetras, tema }
// Caminhos de mídia são relativos à pasta assets/ ("audio/x.mp3", "video/y.mp4", "foto/z.jpg")
// ou endereços http(s); ver MidiasOffline.uri().

data class Pronuncia(val arquivo: String, val video: Boolean)
/** Exemplo com um botão por áudio ("a.mp3 ~ b.mp3" no CSV), como AUDIOS_ARRAY do HTML. */
data class Exemplo(val texto: String, val traducao: String, val audios: List<String>)
data class Imagem(val arquivo: String, val legenda: String)
data class Frase(val original: String, val traducao: String, val audio: String)
data class Texto(val titulo: String, val naoLiteral: String, val frases: List<Frase>)

/** Termo relacionado; [id] é a entrada de destino (vazio: termo sem link). */
data class ItemRelacao(val termo: String, val id: String)
data class GrupoRelacao(val rotulo: String, val itens: List<ItemRelacao>)

data class Acepcao(
    val numero: String,
    val traducao: String,
    val descricao: String,
    val exemplos: List<Exemplo>,
    val imagens: List<Imagem>,
    val videos: List<String>,
    val extras: List<String>,
    val textos: List<Texto>,
)

data class Entrada(
    val id: String,
    /** Termo com as variantes ("yõ ~ yõtam"); cada parte tem a sua pronúncia, como TERMOS_MISTOS. */
    val termo: String,
    val classe: String,
    val categoria: String,
    val subcategoria: String,
    /** Subcampos por posição (SUB_CAMPO_SEMANTICO, _1 … _6); posições vazias no meio são "". */
    val subcategorias: List<String>,
    val fonemica: String,
    val fonetica: String,
    val pronuncias: List<Pronuncia>,
    val relacionados: String,
    val acepcoes: List<Acepcao>,
    /** Posição definida no gerador (ordem das entradas e alfabeto da língua). */
    val ordem: Int = -1,
    /** DESCRICAO_ENTRADA: texto abaixo do termo. */
    val descricao: String = "",
    /** Letra inicial no alfabeto da língua e posição na ordem alfabética ("Organizar de A a Z"). */
    val letra: String = "",
    val ordemAlfa: Int = -1,
    val relacoes: List<GrupoRelacao> = emptyList(),
    /**
     * "Ordenar pelo português": a tradução em destaque no topo do card e do verbete
     * (_TRADUCAO_DESTAQUE do HTML) e a acepção de onde ela veio (_INDICE_ACEPCAO). Vazio fora
     * desse modo. A entrada continua a mesma (mesmo [id]): pode ser salva.
     */
    val destaque: String = "",
    val indiceAcepcao: Int = -1,
) {
    /** Chave única na lista: no modo português a mesma entrada aparece uma vez por tradução. */
    val chave: String get() = if (destaque.isEmpty()) id else "$id${SEPARADOR_INSTANCIA}$indiceAcepcao"
    val modoPortugues: Boolean get() = destaque.isNotEmpty()

    /** Imagem do card: no modo português, a da acepção em destaque, se tiver; senão a primeira. */
    val primeiraImagem: String?
        get() = acepcoes.getOrNull(indiceAcepcao)?.imagens?.firstOrNull()?.arquivo
            ?: acepcoes.firstNotNullOfOrNull { a -> a.imagens.firstOrNull()?.arquivo }

    /** Tradução que o card mostra abaixo do termo (INDEX: a da primeira acepção). */
    val traducaoPrincipal: String get() = acepcoes.firstOrNull()?.traducao.orEmpty()

    /** Termo sem as variantes (TERMO_PARENT do HTML), para a letra inicial. */
    val termoPrincipal: String get() = termo.substringBefore('~').trim()

    /** Partes do termo ("yõ ~ yõtam" → ["yõ", "yõtam"]). */
    val partesTermo: List<String> get() = termo.split('~').map { it.trim() }

    /** Campos em que a busca procura, como aplicarFiltrosEBusca() do HTML: termo, classe, campo e
     *  subcampos, traduções e descrições (separados para um trecho não juntar dois campos). */
    val chaveBusca: String by lazy {
        normalizar(
            (listOf(termo, classe, categoria) + subcategorias + acepcoes.flatMap { listOf(it.traducao, it.descricao) })
                .filter { it.isNotBlank() }.joinToString("\u0001"),
        )
    }

    /** Trilha de categoria ("Animais › Aves › Rapina"), sem "Geral" (montarTrilhaCategoria do HTML). */
    val trilhaCategoria: String
        get() = (listOf(categoria) + subcategorias).map { it.trim() }
            .filter { it.isNotEmpty() && it != "Geral" }.joinToString(" › ")

    /** O filtro de categoria vale para o campo ou qualquer nível de subcampo (como no HTML). */
    fun pertenceA(nome: String) = categoria == nome || subcategorias.any { it == nome }
}

const val SEPARADOR_INSTANCIA = "__pt_"

/** Licença do dicionário (janela "Licença"): texto integral ou link; sem os dois, não aparece. */
data class Licenca(val modo: String = "", val texto: String = "", val url: String = "", val rotulo: String = "", val nome: String = "") {
    val existe: Boolean get() = texto.isNotBlank() || url.isNotBlank()
}

/** Cores do tema do projeto (nomes do config.json → ARGB); as ausentes usam o padrão do HTML (Tema.kt). */
data class Cores(val valores: Map<String, Long> = emptyMap()) {
    operator fun get(nome: String): Long? = valores[nome]
}

data class Config(
    val nome: String,
    val autor: String,
    val versaoApp: String,
    val ano: String,
    val introducao: String,      // HTML simples (vem do editor de introdução do projeto)
    val referencias: List<String>,
    val citacao: String,
    val claro: Cores,
    val escuro: Cores,
    /** Ordem das categorias definida no gerador; vazia em dados antigos. */
    val ordemCategorias: List<String> = emptyList(),
    /** Ordem das letras do alfabeto da língua ("Organizar de A a Z"); vazia em dados antigos. */
    val ordemLetras: List<String> = emptyList(),
    val licenca: Licenca = Licenca(),
    /** Citação e referências em HTML, como as janelas do app HTML (vazias em dados antigos). */
    val citacaoHtml: String = "",
    val referenciasHtml: String = "",
) {
    val temReferencias: Boolean get() = referenciasHtml.isNotBlank() || referencias.any { it.isNotBlank() }
}

data class Dicionario(val config: Config, val entradas: List<Entrada>) {
    /** Opções dos filtros de Ajustes (inicializarFiltros do HTML). */
    val campos: List<String> = entradas.map { it.categoria }.filter { it.isNotBlank() }.distinct()
        .sortedWith(comparadorCampos(config.ordemCategorias))
    val classes: List<String> = entradas.map { it.classe }.filter { it.isNotBlank() }.distinct().sortedWith(colador)
    val porId: Map<String, Entrada> = entradas.associateBy { it.id }
}

/** Minúsculas e sem acentos, para a busca. */
fun normalizar(texto: String): String =
    Normalizer.normalize(texto.lowercase(), Normalizer.Form.NFD).replace(Regex("\\p{Mn}+"), "")

/**
 * "Ordenar pelo português", como aplicarFiltrosEBusca() do HTML: cada entrada aparece uma vez por
 * tradução distinta (sem repetir a mesma tradução), inteira, com a tradução em destaque. Sem
 * nenhuma tradução, aparece uma vez com a primeira tradução ou "Sem tradução".
 */
fun expandirPorTraducao(entradas: List<Entrada>): List<Entrada> {
    val saida = ArrayList<Entrada>(entradas.size)
    for (e in entradas) {
        val vistas = HashSet<String>()
        var gerou = false
        e.acepcoes.forEachIndexed { i, a ->
            val traducao = a.traducao.trim()
            if (traducao.isEmpty() || !vistas.add(normalizar(traducao))) return@forEachIndexed
            gerou = true
            saida += e.copy(destaque = traducao, indiceAcepcao = i)
        }
        if (!gerou) saida += e.copy(destaque = e.traducaoPrincipal.trim().ifEmpty { "Sem tradução" }, indiceAcepcao = 0)
    }
    return saida
}

object LeitorDados {
    fun carregar(context: Context): Dicionario {
        val config = lerConfig(JSONObject(lerAsset(context, "config.json")))
        val raiz = JSONObject(lerAsset(context, "dados.json"))
        val entradas = raiz.getJSONArray("entradas").objetos().map(::lerEntrada)
        return Dicionario(config, entradas)
    }

    private fun lerAsset(context: Context, nome: String): String =
        context.assets.open(nome).bufferedReader(Charsets.UTF_8).use { it.readText() }

    private fun lerEntrada(o: JSONObject) = Entrada(
        id = o.optString("id"),
        ordem = o.optInt("ordem", -1),
        termo = o.optString("termo"),
        classe = o.optString("classe"),
        categoria = o.optString("categoria"),
        subcategoria = o.optString("subcategoria"),
        subcategorias = o.optJSONArray("subcategorias").textos().map { it.trim() },
        fonemica = o.optString("fonemica"),
        fonetica = o.optString("fonetica"),
        descricao = o.optString("descricao"),
        letra = o.optString("letra"),
        ordemAlfa = o.optInt("ordemAlfa", -1),
        pronuncias = o.optJSONArray("pronuncias").objetos().map {
            Pronuncia(it.optString("arquivo"), it.optString("tipo") == "video")
        }.filter { it.arquivo.isNotBlank() },
        relacionados = o.optString("relacionados"),
        relacoes = o.optJSONArray("relacoes").objetos().map { g ->
            GrupoRelacao(
                g.optString("rotulo"),
                g.optJSONArray("itens").objetos().map { ItemRelacao(it.optString("termo"), it.optString("id")) }.filter { it.termo.isNotBlank() },
            )
        }.filter { it.itens.isNotEmpty() },
        acepcoes = o.optJSONArray("acepcoes").objetos().map(::lerAcepcao),
    )

    private fun lerAcepcao(o: JSONObject) = Acepcao(
        numero = o.optString("numero"),
        traducao = o.optString("traducao"),
        descricao = o.optString("descricao"),
        exemplos = o.optJSONArray("exemplos").objetos().map {
            Exemplo(it.optString("texto"), it.optString("traducao"), audiosDoExemplo(it))
        },
        imagens = o.optJSONArray("imagens").objetos().map {
            Imagem(it.optString("arquivo"), it.optString("legenda"))
        }.filter { it.arquivo.isNotBlank() },
        videos = o.optJSONArray("videos").textos().filter { it.isNotBlank() },
        extras = o.optJSONArray("extras").textos().filter { it.isNotBlank() },
        textos = o.optJSONArray("textos").objetos().map { t ->
            Texto(
                titulo = t.optString("titulo"),
                naoLiteral = t.optString("naoLiteral"),
                frases = t.optJSONArray("frases").objetos().map {
                    Frase(it.optString("original"), it.optString("traducao"), it.optString("audio"))
                },
            )
        },
    )

    /** Versão 2: "audios"; versão 1: "audio", que podia trazer vários separados por "~". */
    private fun audiosDoExemplo(o: JSONObject): List<String> {
        val lista = o.optJSONArray("audios").textos().filter { it.isNotBlank() }
        if (lista.isNotEmpty()) return lista
        return o.optString("audio").split('~').map { it.trim() }.filter { it.isNotEmpty() }
            .map { if ('/' in it || it.startsWith("http")) it else "audio/$it" }
    }

    private fun lerConfig(o: JSONObject): Config {
        val tema = o.optJSONObject("tema") ?: JSONObject()
        val lic = o.optJSONObject("licenca")
        return Config(
            nome = o.optString("nome", "Dicionário"),
            autor = o.optString("autor"),
            versaoApp = o.optString("versaoApp"),
            ano = o.optString("ano"),
            introducao = o.optString("introducao"),
            referencias = o.optJSONArray("referencias").textos(),
            referenciasHtml = o.optString("referenciasHtml"),
            citacao = o.optString("citacao"),
            citacaoHtml = o.optString("citacaoHtml"),
            ordemCategorias = o.optJSONArray("ordemCategorias").textos(),
            ordemLetras = o.optJSONArray("ordemLetras").textos().filter { it.isNotBlank() },
            licenca = if (lic == null) Licenca() else Licenca(
                modo = lic.optString("modo"), texto = lic.optString("texto"), url = lic.optString("url"),
                rotulo = lic.optString("rotulo"), nome = lic.optString("nome"),
            ),
            claro = lerCores(tema.optJSONObject("claro")),
            escuro = lerCores(tema.optJSONObject("escuro")),
        )
    }

    private fun lerCores(o: JSONObject?): Cores {
        if (o == null) return Cores()
        val valores = mutableMapOf<String, Long>()
        o.keys().forEach { chave -> corCss(o.optString(chave))?.let { valores[chave] = it } }
        return Cores(valores)
    }

    /** "#rgb", "#rrggbb" ou "rgb(a)(r, g, b[, a])" → ARGB; outros formatos ficam com a cor padrão. */
    fun corCss(valor: String): Long? {
        val v = valor.trim()
        if (v.startsWith("#")) {
            val hex = v.removePrefix("#")
            val completo = when (hex.length) {
                3 -> hex.map { "$it$it" }.joinToString("")
                6 -> hex
                else -> return null
            }
            return completo.toLongOrNull(16)?.let { 0xFF000000L or it }
        }
        val partes = Regex("rgba?\\(([^)]*)\\)").matchEntire(v)?.groupValues?.get(1)
            ?.split(',')?.map { it.trim() } ?: return null
        if (partes.size < 3) return null
        val (r, g, b) = partes.take(3).map { it.toFloatOrNull()?.toInt()?.coerceIn(0, 255) ?: return null }
        val a = partes.getOrNull(3)?.toFloatOrNull()?.coerceIn(0f, 1f) ?: 1f
        return ((a * 255).toLong() shl 24) or (r.toLong() shl 16) or (g.toLong() shl 8) or b.toLong()
    }

    private fun JSONArray?.objetos(): List<JSONObject> =
        if (this == null) emptyList() else (0 until length()).mapNotNull { optJSONObject(it) }

    private fun JSONArray?.textos(): List<String> =
        if (this == null) emptyList() else (0 until length()).map { optString(it) }
}
