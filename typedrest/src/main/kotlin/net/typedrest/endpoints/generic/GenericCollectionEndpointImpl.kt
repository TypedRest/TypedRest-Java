package net.typedrest.endpoints.generic

import net.typedrest.displayName
import net.typedrest.endpoints.*
import net.typedrest.http.*
import net.typedrest.javaTypeOf
import net.typedrest.rawClass
import okhttp3.*
import okhttp3.ResponseBody.Companion.toResponseBody
import java.lang.reflect.Type
import java.net.URI

/**
 * Endpoint for a collection of [TEntity]s addressable as [TElementEndpoint]s.
 *
 * Use the more constrained [CollectionEndpointImpl] when possible.
 *
 * @param referrer The endpoint used to navigate to this one.
 * @param relativeUri The URI of this endpoint relative to the [referrer]'s.
 * @param entityType The type of individual elements in the collection.
 * @param elementEndpointFactory The factory for constructing [TElementEndpoint]s to provide for individual elements.
 * @param TEntity The type of individual elements in the collection.
 * @param TElementEndpoint The type of [ElementEndpoint] to provide for individual [TEntity]s.
 */
open class GenericCollectionEndpointImpl<TEntity, TElementEndpoint : ElementEndpoint<TEntity>>(
    referrer: Endpoint,
    relativeUri: URI,
    private val entityType: Type,
    private val elementEndpointFactory: (referrer: Endpoint, relativeUri: URI) -> TElementEndpoint
) : AbstractCachingEndpoint(referrer, relativeUri), GenericCollectionEndpoint<TEntity, TElementEndpoint> {
    /**
     * Creates a new element collection endpoint.
     *
     * @param referrer The endpoint used to navigate to this one.
     * @param relativeUri The URI of this endpoint relative to the [referrer]'s. Add a `./` prefix here to imply a trailing slash on referrer's URI.
     * @param entityType The type of individual elements in the collection.
     * @param elementEndpointFactory The factory for constructing [TElementEndpoint]s to provide for individual elements.
     */
    constructor(referrer: Endpoint, relativeUri: String, entityType: Type, elementEndpointFactory: (referrer: Endpoint, relativeUri: URI) -> TElementEndpoint) :
        this(referrer, URI(relativeUri), entityType, elementEndpointFactory)

    /**
     * Creates a new element collection endpoint.
     *
     * @param referrer The endpoint used to navigate to this one.
     * @param relativeUri The URI of this endpoint relative to the [referrer]'s.
     * @param entityType The type of individual elements in the collection.
     * @param elementEndpointFactory The factory for constructing [TElementEndpoint]s to provide for individual elements.
     */
    @Suppress("USELESS_CAST") // Cast selects the Type overload
    constructor(referrer: Endpoint, relativeUri: URI, entityType: Class<TEntity>, elementEndpointFactory: (referrer: Endpoint, relativeUri: URI) -> TElementEndpoint) :
        this(referrer, relativeUri, entityType as Type, elementEndpointFactory)

    /**
     * Creates a new element collection endpoint.
     *
     * @param referrer The endpoint used to navigate to this one.
     * @param relativeUri The URI of this endpoint relative to the [referrer]'s. Add a `./` prefix here to imply a trailing slash on referrer's URI.
     * @param entityType The type of individual elements in the collection.
     * @param elementEndpointFactory The factory for constructing [TElementEndpoint]s to provide for individual elements.
     */
    @Suppress("USELESS_CAST") // Cast selects the Type overload
    constructor(referrer: Endpoint, relativeUri: String, entityType: Class<TEntity>, elementEndpointFactory: (referrer: Endpoint, relativeUri: URI) -> TElementEndpoint) :
        this(referrer, URI(relativeUri), entityType as Type, elementEndpointFactory)

    init {
        setDefaultLinkTemplate("child", "./{id}")
    }

    override operator fun get(id: String): TElementEndpoint {
        return elementEndpointFactory(this, linkTemplate("child", mapOf("id" to id)))
    }

    override operator fun get(entity: TEntity): TElementEndpoint =
        get(
            tryGetId(entity) ?: throw IllegalStateException("${entityType.displayName} has no property named id.")
        )

    override val readAllAllowed: Boolean?
        get() = isMethodAllowed(HttpMethod.GET)

    override fun readAll(): List<TEntity> =
        getContent()?.let { deserializeList<TEntity>(it, entityType) }
            ?: throw IllegalStateException("Result not deserializable as List<${entityType.displayName}>")

    /**
     * The value used for [HttpContentRangeHeader.unit].
     */
    var rangeUnit: String = "elements"

    override fun handleCapabilities(response: Response) {
        super.handleCapabilities(response)

        // 304 responses may omit unchanged headers
        if (response.code == HttpStatusCode.NotModified.code && response.header("Accept-Ranges") == null) return
        readRangeAllowed = response.headers("Accept-Ranges")
            .flatMap { it.split(",") }
            .map { it.trim() }
            .contains(rangeUnit)
    }

    override var readRangeAllowed: Boolean? = null

    override fun readRange(from: Long?, to: Long?): PartialResponse<TEntity> =
        execute(Request.Builder().get().uri(uri).header("Range", "${rangeUnit}=${from ?: ""}-${to ?: ""}").build())
            .use { response ->
                PartialResponse(
                    deserializeList(response.body, entityType) ?: throw IllegalStateException("Result not deserializable as List<${entityType.displayName}>"),
                    HttpContentRangeHeader.parse(response.headers)
                )
            }

    override val createAllowed: Boolean?
        get() = isMethodAllowed(HttpMethod.POST)

    override fun create(entity: TEntity): TElementEndpoint? =
        execute(Request.Builder().post(serialize(entity, entityType)).uri(uri).build()).use { response ->
            val bodyByteString = response.body.byteString()
            val contentType = response.body.contentType()
            val responseCache = ResponseCache.from(response, bodyByteString, contentType)

            val location = response.header("Location")
            val elementEndpoint = if (location != null) {
                // Explicit element endpoint URL from "Location" header
                elementEndpointFactory(this, URI(location))
            } else {
                // Infer URL from entity ID in response body
                bodyByteString.takeIf { it.size > 0 }
                    ?.toResponseBody(contentType)
                    ?.let { deserialize<TEntity>(it, entityType) }
                    ?.let(::tryGetId)
                    ?.let(::get)
            }

            if (elementEndpoint is CachingEndpoint) {
                elementEndpoint.responseCache = responseCache
            }

            elementEndpoint
        }

    override fun handleLinks(response: Response) {
        // Links in the response describe the new element, not the collection
        if (response.request.method != HttpMethod.POST.name) super.handleLinks(response)
    }

    private fun tryGetId(entity: TEntity) =
        entityType.rawClass()?.methods?.firstOrNull { it.name.lowercase() == "getid" }
            ?.invoke(entity)?.toString()

    override val createAllAllowed: Boolean?
        get() = isMethodAllowed(HttpMethod.PATCH)

    override fun createAll(entities: Iterable<TEntity>) =
        execute(Request.Builder().patch(serializeList(entities, entityType)).uri(uri).build()).close()

    override val setAllAllowed: Boolean?
        get() = isMethodAllowed(HttpMethod.PUT)

    override fun setAll(entities: Iterable<TEntity>) {
        putContent(serializeList(entities, entityType)).close()
    }
}

/**
 * Creates a new element collection endpoint, taking the entity type from the reified type argument.
 *
 * @param referrer The endpoint used to navigate to this one.
 * @param relativeUri The URI of this endpoint relative to the [referrer]'s.
 * @param elementEndpointFactory The factory for constructing [TElementEndpoint]s to provide for individual elements.
 * @param TEntity The type of individual elements in the collection. Can be a generic type such as `Versioned<Contact>`.
 * @param TElementEndpoint The type of [ElementEndpoint] to provide for individual [TEntity]s.
 */
inline fun <reified TEntity, TElementEndpoint : ElementEndpoint<TEntity>> GenericCollectionEndpointImpl(
    referrer: Endpoint,
    relativeUri: URI,
    noinline elementEndpointFactory: (referrer: Endpoint, relativeUri: URI) -> TElementEndpoint
): GenericCollectionEndpointImpl<TEntity, TElementEndpoint> =
    GenericCollectionEndpointImpl(referrer, relativeUri, javaTypeOf<TEntity>(), elementEndpointFactory)

/**
 * Creates a new element collection endpoint, taking the entity type from the reified type argument.
 *
 * @param referrer The endpoint used to navigate to this one.
 * @param relativeUri The URI of this endpoint relative to the [referrer]'s. Add a `./` prefix here to imply a trailing slash on referrer's URI.
 * @param elementEndpointFactory The factory for constructing [TElementEndpoint]s to provide for individual elements.
 * @param TEntity The type of individual elements in the collection. Can be a generic type such as `Versioned<Contact>`.
 * @param TElementEndpoint The type of [ElementEndpoint] to provide for individual [TEntity]s.
 */
inline fun <reified TEntity, TElementEndpoint : ElementEndpoint<TEntity>> GenericCollectionEndpointImpl(
    referrer: Endpoint,
    relativeUri: String,
    noinline elementEndpointFactory: (referrer: Endpoint, relativeUri: URI) -> TElementEndpoint
): GenericCollectionEndpointImpl<TEntity, TElementEndpoint> =
    GenericCollectionEndpointImpl(referrer, relativeUri, javaTypeOf<TEntity>(), elementEndpointFactory)
