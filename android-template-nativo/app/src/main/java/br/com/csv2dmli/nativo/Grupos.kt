package br.com.csv2dmli.nativo

import java.text.Collator
import java.text.Normalizer
import java.util.Locale

// Ordem e agrupamento da lista principal com as mesmas regras do template HTML
// (config/templates/html-cards/template.html: aplicarFiltrosEBusca, caminhosGrupoItem,
// calcularContagemCaminhos, criarTituloCategoria e a montagem dos títulos ao percorrer as entradas):
// - por categoria: campo semântico ("Outros" quando vazio), subcampos e a posição do gerador;
//   "Geral" não vira título; nível intermediário sem termos próprios não ganha título e vai como
//   trilha no seguinte ("Aves › Rapina"); estilo 0 = campo (fixo no topo), 1 = subcampo, 2 = demais;
// - "Organizar de A a Z": um título por letra, no alfabeto da língua (ou do português, com
//   "Ordenar pelo português").

private const val GERAL = "Geral"
private const val OUTROS = "Outros"
private const val NIVEIS = 8   // CAMPO_SEMANTICO + SUB_CAMPO_SEMANTICO + _1 … _6

sealed interface Linha {
    val chave: String

    /** Nível 0: campo semântico (ou letra, em A–Z). */
    data class TituloCampo(val nome: String, val caminho: String, val total: Int, val colapsado: Boolean) : Linha {
        override val chave get() = "t:$caminho"
    }

    /** Atalhos para os subcampos, logo abaixo do título do campo: (nome, caminho). */
    data class Subcampos(val caminho: String, val itens: List<Pair<String, String>>) : Linha {
        override val chave get() = "s:$caminho"
    }

    /** Níveis 1 e 2+ (nivelVisual 1 ou 2). */
    data class Titulo(
        val nivelVisual: Int, val trilha: List<String>, val nome: String,
        val caminho: String, val total: Int, val colapsado: Boolean,
    ) : Linha {
        override val chave get() = "t:$caminho"
    }

    /** Uma linha de cards (1 ou 2 colunas) ou um verbete do modo lista. */
    data class Itens(val entradas: List<Entrada>) : Linha {
        override val chave get() = "e:" + entradas.joinToString(",") { it.chave }
    }
}

/**
 * Linhas a exibir e, para ir até uma categoria, os títulos na ordem com o caminho normalizado
 * (sem "Geral") de cada um, incluindo os níveis agrupados na trilha do título.
 */
data class Grupos(val linhas: List<Linha>, val titulos: List<Pair<String, Int>>)

val colador: Collator = Collator.getInstance(Locale.forLanguageTag("pt-BR"))
/** localeCompare(..., { sensitivity: 'base' }): ignora acentos e maiúsculas. */
private val coladorBase: Collator = (Collator.getInstance(Locale.forLanguageTag("pt-BR"))).apply { strength = Collator.PRIMARY }

/** Caminho "A|Geral|B" → "A|B" (normalizar de irParaCategoria no HTML). */
fun normalizarCaminho(c: String): String = c.split('|').filter { it.isNotEmpty() && it != GERAL }.joinToString("|")

/** Campos na ordem definida no gerador; os que não constam vão para o fim, em ordem alfabética. */
fun comparadorCampos(ordem: List<String>): Comparator<String> {
    val posicoes = ordem.withIndex().associate { (i, campo) -> campo to i }
    return Comparator { a, b ->
        val pa = posicoes[a] ?: ordem.size
        val pb = posicoes[b] ?: ordem.size
        if (pa != pb) pa - pb else colador.compare(a, b)
    }
}

/** extrairLetraPt do HTML: primeira letra sem acento, em maiúscula; "#" se não for letra. */
fun letraPt(texto: String): String {
    val base = texto.replace(Regex("[⁰¹²³⁴-⁹]+$"), "").trim()
    if (base.isEmpty()) return "#"
    val semPontuacao = base.replace(Regex("^[^\\p{L}\\p{N}]+"), "")
    val alvo = semPontuacao.ifEmpty { base }
    val semAcento = Normalizer.normalize(alvo, Normalizer.Form.NFD).replace(Regex("[̀-ͯ]"), "")
    val cp = semAcento.codePointAt(0)
    return if (Character.isLetter(cp)) String(Character.toChars(cp)).uppercase(Locale.forLanguageTag("pt-BR")) else "#"
}

/** Letra do grupo em "A a Z": da tradução em destaque (português) ou do alfabeto da língua. */
fun letraDe(e: Entrada): String =
    if (e.modoPortugues) letraPt(e.destaque) else e.letra.ifBlank { letraPt(e.termoPrincipal.ifBlank { e.termo }) }

private fun compararLetras(a: String, b: String, ordem: List<String>): Int {
    if (a == b) return 0
    if (a == "#") return 1
    if (b == "#") return -1
    val ia = ordem.indexOf(a)
    val ib = ordem.indexOf(b)
    if (ia >= 0 && ib >= 0) return ia - ib
    if (ia >= 0) return -1
    if (ib >= 0) return 1
    return colador.compare(a, b)
}

private fun ordemAlfaDe(e: Entrada) = if (e.ordemAlfa >= 0) e.ordemAlfa else if (e.ordem >= 0) e.ordem else 0

/** compararEmPt do HTML: tradução em destaque sem acento, depois exata, depois a ordem alfabética. */
private val compararEmPt = Comparator<Entrada> { a, b ->
    val base = coladorBase.compare(a.destaque, b.destaque)
    if (base != 0) return@Comparator base
    val exato = colador.compare(a.destaque, b.destaque)
    if (exato != 0) exato else ordemAlfaDe(a) - ordemAlfaDe(b)
}

/** Níveis de agrupamento da entrada (caminhosGrupoItem do HTML), sempre com [NIVEIS] posições. */
fun valoresDe(e: Entrada, organizarAZ: Boolean): List<String> {
    val v = ArrayList<String>(NIVEIS)
    if (organizarAZ) {
        v.add(letraDe(e))
    } else {
        v.add(e.categoria.ifBlank { OUTROS })
        e.subcategorias.take(NIVEIS - 1).forEach { v.add(it.trim()) }
    }
    while (v.size < NIVEIS) v.add("")
    return v
}

/** Ordem da lista, como aplicarFiltrosEBusca() do HTML (depois da busca e dos filtros). */
fun ordenar(entradas: List<Entrada>, organizarAZ: Boolean, config: Config): List<Entrada> {
    // Pares (entrada, níveis): a entrada é data class e não serve de chave barata num mapa
    val pares = entradas.map { it to valoresDe(it, organizarAZ) }
    if (organizarAZ) {
        return pares.sortedWith { (a, va), (b, vb) ->
            val la = va[0]
            val lb = vb[0]
            if (a.modoPortugues) {
                if (la != lb) return@sortedWith compararLetras(la, lb, emptyList())
                return@sortedWith compararEmPt.compare(a, b)
            }
            if (la != lb) return@sortedWith compararLetras(la, lb, config.ordemLetras)
            val diff = ordemAlfaDe(a) - ordemAlfaDe(b)
            if (diff != 0) diff else colador.compare(a.termo, b.termo)
        }.map { it.first }
    }
    val campos = comparadorCampos(config.ordemCategorias)
    return pares.sortedWith { (a, va), (b, vb) ->
        if (va[0] != vb[0]) return@sortedWith campos.compare(va[0], vb[0])
        for (i in 1 until NIVEIS) {
            if (va[i] != vb[i]) return@sortedWith colador.compare(va[i], vb[i])
        }
        if (a.modoPortugues) compararEmPt.compare(a, b) else a.ordem - b.ordem
    }.map { it.first }
}

/** Primeiro subnível (sem "Geral") de cada campo, no dicionário inteiro (arvoreSemantica do HTML). */
fun subcamposPorCampo(entradas: List<Entrada>): Map<String, List<String>> {
    val filhos = HashMap<String, MutableSet<String>>()
    for (e in entradas) {
        val niveis = (listOf(e.categoria) + e.subcategorias).map { it.trim() }.filter { it.isNotEmpty() && it != GERAL }
        if (niveis.size >= 2) filhos.getOrPut(niveis[0]) { HashSet() }.add(niveis[1])
    }
    return filhos.mapValues { (_, v) -> v.sortedWith(colador) }
}

/**
 * @param entradas já filtradas e ordenadas com [ordenar]
 * @param colunas 1 ou 2 (modo cards); no modo lista, 1
 * @param colapsados caminhos ("Animais|Aves") recolhidos pelo usuário
 * @param subcampos atalhos abaixo de cada campo ([subcamposPorCampo]); vazio em A–Z
 */
fun montarGrupos(
    entradas: List<Entrada>, colunas: Int, colapsados: Set<String>, organizarAZ: Boolean,
    subcampos: Map<String, List<String>>,
): Grupos {
    val todosVals = entradas.map { valoresDe(it, organizarAZ) }
    fun caminho(vals: List<String>, ate: Int) = vals.take(ate + 1).filter { it.isNotEmpty() }.joinToString("|")

    // Contagens por caminho (todos os níveis) e de termos diretos de cada caminho
    val contagem = HashMap<String, Int>()
    val direta = HashMap<String, Int>()
    for (vals in todosVals) {
        for (i in 0 until NIVEIS) {
            if (vals[i].isEmpty()) continue
            val c = caminho(vals, i)
            contagem[c] = (contagem[c] ?: 0) + 1
        }
        val proprios = vals.filter { it.isNotEmpty() }.toMutableList()
        if (!organizarAZ) while (proprios.size > 1 && proprios.last() == GERAL) proprios.removeAt(proprios.lastIndex)
        val cd = proprios.joinToString("|")
        direta[cd] = (direta[cd] ?: 0) + 1
    }

    val linhas = ArrayList<Linha>()
    val titulos = ArrayList<Pair<String, Int>>()
    val pendentes = ArrayList<Entrada>()
    fun descarregar() {
        pendentes.chunked(colunas.coerceAtLeast(1)).forEach { linhas.add(Linha.Itens(it)) }
        pendentes.clear()
    }
    fun ocultoPor(c: String): Boolean {
        val partes = c.split('|')
        return (1 until partes.size).any { j -> partes.take(j).joinToString("|") in colapsados }
    }

    var ultimos = List(NIVEIS) { "" }
    entradas.forEachIndexed { idx, e ->
        val vals = todosVals[idx]
        val mudou = (0 until NIVEIS).firstOrNull { vals[it] != ultimos[it] } ?: -1
        ultimos = vals
        if (mudou != -1) {
            descarregar()
            fun ehTitulo(i: Int) = vals[i].isNotEmpty() && (organizarAZ || vals[i] != GERAL)
            fun agrupavel(i: Int): Boolean {
                if (i == 0 || !ehTitulo(i)) return false
                val temFilho = vals.drop(i + 1).any { it.isNotEmpty() && it != GERAL }
                return temFilho && (direta[caminho(vals, i)] ?: 0) == 0
            }
            val agrupados = ArrayList<String>()
            for (i in 1 until mudou) {
                if (!ehTitulo(i)) continue
                if (agrupavel(i)) agrupados.add(vals[i]) else agrupados.clear()
            }
            for (i in mudou until NIVEIS) {
                if (!ehTitulo(i)) continue
                if (agrupavel(i)) { agrupados.add(vals[i]); continue }
                val c = caminho(vals, i)
                val total = contagem[c] ?: 0
                if (!ocultoPor(c)) {
                    titulos.add(normalizarCaminho(c) to linhas.size)
                    if (i == 0) {
                        linhas.add(Linha.TituloCampo(vals[0], c, total, c in colapsados))
                        val subs = if (organizarAZ) null else subcampos[vals[0]]
                        if (!subs.isNullOrEmpty() && c !in colapsados) {
                            linhas.add(Linha.Subcampos(c, subs.map { it to normalizarCaminho("$c|$it") }))
                        }
                    } else {
                        val nivelVisual = minOf(i - agrupados.size, 2)
                        val trilha = when {
                            agrupados.isNotEmpty() -> agrupados.toList()
                            nivelVisual == 2 -> listOfNotNull(vals.take(i).lastOrNull { it.isNotEmpty() && it != GERAL })
                            else -> emptyList()
                        }
                        linhas.add(Linha.Titulo(nivelVisual, trilha, vals[i], c, total, c in colapsados))
                    }
                }
                agrupados.clear()
            }
        }
        // O termo some se algum nível do seu caminho estiver recolhido
        val partes = caminho(vals, NIVEIS - 1).split('|')
        val oculto = (1..partes.size).any { j -> partes.take(j).joinToString("|") in colapsados }
        if (!oculto) pendentes.add(e)
    }
    descarregar()
    return Grupos(linhas, titulos)
}
