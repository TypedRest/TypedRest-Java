package net.typedrest.links

import okhttp3.Response

/**
 * Extracts links from HTTP headers.
 */
class HeaderLinkExtractor : LinkExtractor {
    companion object {
        private val regexHeaderLinks = Regex("""<[^>]*>\s*(;\s*[^()<>@,;:"/\[\]?={} \t]+=(([^()<>@,;:"/\[\]?={} \t]+)|("[^"]*")))*(,|$)""")
        private val regexLinkFields = Regex("""[^()<>@,;:"/\[\]?={} \t]+=(([^()<>@,;:"/\[\]?={} \t]+)|("[^"]*"))""")
    }

    override fun getLinks(response: Response): List<Link> =
        response.headers("Link")
            .flatMap { headerValue -> regexHeaderLinks.findAll(headerValue).toList() }
            .flatMap { parseLinks(it.value) }
            .toList()

    private fun parseLinks(value: String): List<Link> {
        val split = value.split('>', limit = 2)
        val href = split[0].substring(1)
        var rel: String? = null
        var title: String? = null
        var templated = false

        regexLinkFields.findAll(split[1]).forEach { matchResult ->
            val param = matchResult.groups.first()!!.value
            val paramSplit = param.split('=', limit = 2)
            if (paramSplit.size != 2) return@forEach
            when (paramSplit[0]) {
                "rel" -> rel = paramSplit[1].unquote()
                "title" -> title = paramSplit[1].unquote()
                "templated" -> templated = paramSplit[1].toBoolean()
            }
        }

        return (rel ?: throw IllegalArgumentException("The link header is lacking the mandatory 'rel' field."))
            .split(' ')
            .filter { it.isNotEmpty() }
            .map { Link(it, href, title, templated) }
    }

    private fun String.unquote() = removeSurrounding("\"")
}
