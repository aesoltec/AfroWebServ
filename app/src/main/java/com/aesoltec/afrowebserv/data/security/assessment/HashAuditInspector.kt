package com.aesoltec.afrowebserv.data.security.assessment

enum class HashStrengthRating(val label: String) {
    CRITICAL("Obsolète / Critique"),
    WEAK("Faible"),
    MODERATE("Acceptable (legacy)"),
    STRONG("Recommandé")
}

data class HashAuditResult(
    val detectedFormat: String,
    val lengthChars: Int,
    val rating: HashStrengthRating,
    val isSaltedFormat: Boolean,
    val summary: String,
    val recommendation: String
)

/**
 * Inspecteur cryptographique hors-ligne de format et robustesse de hash (`DEF-13`).
 * Analyse uniquement la structure/algorithme déclaré afin d'identifier les formats faibles
 * (MD5, SHA-1, NTLM, LM) et recommander Argon2id / bcrypt / scrypt.
 * Zéro cassage, zéro dictionnaire, zéro force brute, zéro envoi réseau.
 */
object HashAuditInspector {

    private val HEX_REGEX = Regex("^[a-fA-F0-9]+$")

    fun inspect(rawHash: String): HashAuditResult {
        val clean = rawHash.trim()
        if (clean.isEmpty()) {
            return HashAuditResult(
                detectedFormat = "Vide",
                lengthChars = 0,
                rating = HashStrengthRating.WEAK,
                isSaltedFormat = false,
                summary = "Collez un hash ou un préfixe cryptographique pour vérifier sa conformité.",
                recommendation = "Privilégiez Argon2id (m=64MiB, t=3, p=1) ou bcrypt (cost >= 12)."
            )
        }

        return when {
            clean.startsWith("\$argon2id\$") -> HashAuditResult(
                detectedFormat = "Argon2id (PHC)",
                lengthChars = clean.length,
                rating = HashStrengthRating.STRONG,
                isSaltedFormat = true,
                summary = "Algorithme moderne résistant au GPU/ASIC avec sel intégré.",
                recommendation = "Conforme aux recommandations OWASP ; vérifiez que mémoire >= 19 MiB et itérations >= 2."
            )
            clean.startsWith("\$argon2i\$") || clean.startsWith("\$argon2d\$") -> HashAuditResult(
                detectedFormat = "Argon2 (variante i/d)",
                lengthChars = clean.length,
                rating = HashStrengthRating.STRONG,
                isSaltedFormat = true,
                summary = "Fonction de hachage moderne avec sel intégré.",
                recommendation = "Privilégiez Argon2id lors de la prochaine migration pour une résistance hybride optimale."
            )
            clean.startsWith("\$2a\$") || clean.startsWith("\$2b\$") || clean.startsWith("\$2y\$") -> {
                val cost = clean.split('$').getOrNull(2)?.toIntOrNull() ?: 0
                val strong = cost >= 10
                HashAuditResult(
                    detectedFormat = "bcrypt (cost=$cost)",
                    lengthChars = clean.length,
                    rating = if (strong) HashStrengthRating.STRONG else HashStrengthRating.MODERATE,
                    isSaltedFormat = true,
                    summary = if (strong) "Format salé robuste adapté au stockage des mots de passe." else "bcrypt détecté avec facteur de coût faible ($cost).",
                    recommendation = if (strong) "Conservez un cost >= 12 sur les serveurs modernes." else "Augmentez le facteur de coût à >= 12 ou migrez vers Argon2id."
                )
            }
            clean.startsWith("\$scrypt\$") -> HashAuditResult(
                detectedFormat = "scrypt",
                lengthChars = clean.length,
                rating = HashStrengthRating.STRONG,
                isSaltedFormat = true,
                summary = "Fonction mémoire-dure salée conforme aux bonnes pratiques.",
                recommendation = "Maintenez des paramètres N/r/p conformes à OWASP."
            )
            clean.startsWith("\$6\$") -> HashAuditResult(
                detectedFormat = "SHA-512 crypt (Linux /etc/shadow)",
                lengthChars = clean.length,
                rating = HashStrengthRating.MODERATE,
                isSaltedFormat = true,
                summary = "Format UNIX salé standard mais moins résistant au GPU que yescrypt/Argon2id.",
                recommendation = "Utilisez yescrypt (`\$y\$`) ou Argon2id sur les déploiements Linux récents."
            )
            clean.startsWith("\$y\$") -> HashAuditResult(
                detectedFormat = "yescrypt (Linux moderne)",
                lengthChars = clean.length,
                rating = HashStrengthRating.STRONG,
                isSaltedFormat = true,
                summary = "Format UNIX moderne résistant aux attaques matérielles.",
                recommendation = "Conforme aux standards actuels de durcissement Linux."
            )
            clean.startsWith("\$5\$") -> HashAuditResult(
                detectedFormat = "SHA-256 crypt (legacy)",
                lengthChars = clean.length,
                rating = HashStrengthRating.WEAK,
                isSaltedFormat = true,
                summary = "Format UNIX ancien moins robuste que SHA-512 crypt ou yescrypt.",
                recommendation = "Migrez vers yescrypt ou Argon2id."
            )
            clean.startsWith("\$1\$") || clean.startsWith("\$apr1\$") -> HashAuditResult(
                detectedFormat = "MD5 crypt (\$1\$ / Apache APR1)",
                lengthChars = clean.length,
                rating = HashStrengthRating.CRITICAL,
                isSaltedFormat = true,
                summary = "Algorithme MD5 obsolète et très rapide à évaluer massivement.",
                recommendation = "Remplacez immédiatement par bcrypt, yescrypt ou Argon2id."
            )
            clean.startsWith("pbkdf2", ignoreCase = true) || clean.startsWith("\$pbkdf2") -> HashAuditResult(
                detectedFormat = "PBKDF2",
                lengthChars = clean.length,
                rating = HashStrengthRating.MODERATE,
                isSaltedFormat = true,
                summary = "Fonction dérivée salée ; sa solidité dépend du nombre d'itérations.",
                recommendation = "Vérifiez >= 600 000 itérations (HMAC-SHA256) ou migrez vers Argon2id."
            )
            HEX_REGEX.matches(clean) && clean.length == 32 -> HashAuditResult(
                detectedFormat = "MD5 / NTLM (32 hex, sans sel)",
                lengthChars = 32,
                rating = HashStrengthRating.CRITICAL,
                isSaltedFormat = false,
                summary = "Empreinte rapide non salée (MD5 ou NTLM Windows) — non conforme pour des mots de passe.",
                recommendation = "Migrez les applications vers Argon2id/bcrypt et activez Kerberos/AES sur Windows/AD."
            )
            HEX_REGEX.matches(clean) && clean.length == 40 -> HashAuditResult(
                detectedFormat = "SHA-1 (40 hex, sans sel)",
                lengthChars = 40,
                rating = HashStrengthRating.CRITICAL,
                isSaltedFormat = false,
                summary = "SHA-1 est cryptographiquement déprécié et sans sel.",
                recommendation = "Migrez vers Argon2id / bcrypt pour les mots de passe ou SHA-256/512 pour l'intégrité."
            )
            HEX_REGEX.matches(clean) && clean.length == 64 -> HashAuditResult(
                detectedFormat = "SHA-256 (64 hex, brut)",
                lengthChars = 64,
                rating = HashStrengthRating.WEAK,
                isSaltedFormat = false,
                summary = "SHA-256 brut convient à l'intégrité de fichiers, PAS au stockage de mots de passe.",
                recommendation = "Pour des mots de passe, remplacez par Argon2id, scrypt ou bcrypt avec sel unique."
            )
            HEX_REGEX.matches(clean) && clean.length == 128 -> HashAuditResult(
                detectedFormat = "SHA-512 (128 hex, brut)",
                lengthChars = 128,
                rating = HashStrengthRating.WEAK,
                isSaltedFormat = false,
                summary = "Empreinte rapide sans étirement de clé ; adaptée aux checksums, pas aux mots de passe.",
                recommendation = "Utilisez Argon2id ou bcrypt (cost >= 12) pour l'authentification."
            )
            else -> HashAuditResult(
                detectedFormat = "Format non reconnu / personnalisé",
                lengthChars = clean.length,
                rating = HashStrengthRating.MODERATE,
                isSaltedFormat = clean.contains('$'),
                summary = "Signature non standard (${clean.length} caractères).",
                recommendation = "Vérifiez que votre backend utilise un format PHC standardisé (Argon2id, bcrypt, scrypt)."
            )
        }
    }
}
