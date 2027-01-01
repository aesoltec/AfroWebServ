package com.aesoltec.afrowebserv.ui.navigation

/**
 * Pile d'historique légère et dédupliquée pour les onglets principaux
 * (Accueil / Outils / Plus). Permet au bouton Retour de revenir à l'onglet
 * réellement visité juste avant (ex: Accueil → Outils → Plus → Retour → Outils → Retour → Accueil),
 * sans dupliquer les entrées dans la pile NavHost.
 */
enum class TopLevelTabKey {
    HOME,
    OUTILS,
    PLUS
}

class TopLevelTabBackStack(initial: List<TopLevelTabKey> = listOf(TopLevelTabKey.HOME)) {
    private val stack = ArrayDeque<TopLevelTabKey>()

    init {
        val cleaned = initial.filterIndexed { idx, key -> idx == 0 || key != initial[idx - 1] }
        if (cleaned.isEmpty()) {
            stack.addLast(TopLevelTabKey.HOME)
        } else {
            cleaned.forEach { stack.addLast(it) }
        }
    }

    val current: TopLevelTabKey
        get() = stack.lastOrNull() ?: TopLevelTabKey.HOME

    val canGoBack: Boolean
        get() = stack.size > 1

    fun snapshot(): List<TopLevelTabKey> = stack.toList()

    /**
     * Enregistre une navigation explicite vers un onglet principal.
     * - Vers [TopLevelTabKey.HOME] : réinitialise la pile à `[HOME]` (ancre de sortie).
     * - Vers un autre onglet : déplace l'onglet au sommet sans doublon.
     */
    fun visit(tab: TopLevelTabKey): TopLevelTabKey {
        if (tab == TopLevelTabKey.HOME) {
            stack.clear()
            stack.addLast(TopLevelTabKey.HOME)
            return tab
        }
        if (stack.lastOrNull() == tab) return tab
        stack.remove(tab)
        if (stack.isEmpty()) {
            stack.addLast(TopLevelTabKey.HOME)
        }
        stack.addLast(tab)
        return tab
    }

    /**
     * Retire l'onglet courant et retourne l'onglet précédent, ou `null` si déjà à la racine.
     */
    fun pop(): TopLevelTabKey? {
        if (stack.size <= 1) return null
        stack.removeLast()
        return stack.last()
    }
}
