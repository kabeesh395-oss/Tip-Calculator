package com.example.data

import com.squareup.moshi.Json
import com.squareup.moshi.JsonClass
import com.squareup.moshi.Moshi
import com.squareup.moshi.kotlin.reflect.KotlinJsonAdapterFactory
import kotlinx.coroutines.CancellationException
import okhttp3.OkHttpClient
import retrofit2.HttpException
import retrofit2.Retrofit
import retrofit2.converter.moshi.MoshiConverterFactory
import retrofit2.http.GET
import retrofit2.http.Path
import retrofit2.http.Query
import java.io.IOException
import java.util.concurrent.TimeUnit

@JsonClass(generateAdapter = true)
data class GitHubOwnerDto(
    @Json(name = "login") val login: String = "",
    @Json(name = "avatar_url") val avatarUrl: String = "",
    @Json(name = "html_url") val htmlUrl: String = ""
)

@JsonClass(generateAdapter = true)
data class GitHubLicenseDto(
    @Json(name = "spdx_id") val spdxId: String? = null,
    @Json(name = "name") val name: String? = null
)

@JsonClass(generateAdapter = true)
data class GitHubRepoDto(
    @Json(name = "id") val id: Long = 0L,
    @Json(name = "name") val name: String = "",
    @Json(name = "full_name") val fullName: String = "",
    @Json(name = "description") val description: String? = null,
    @Json(name = "html_url") val htmlUrl: String = "",
    @Json(name = "language") val language: String? = null,
    @Json(name = "stargazers_count") val stargazersCount: Int = 0,
    @Json(name = "forks_count") val forksCount: Int = 0,
    @Json(name = "open_issues_count") val openIssuesCount: Int = 0,
    @Json(name = "updated_at") val updatedAt: String? = null,
    @Json(name = "topics") val topics: List<String> = emptyList(),
    @Json(name = "owner") val owner: GitHubOwnerDto? = null,
    @Json(name = "license") val license: GitHubLicenseDto? = null,
    @Json(name = "fork") val fork: Boolean = false
)

@JsonClass(generateAdapter = true)
data class GitHubSearchResponse(
    @Json(name = "total_count") val totalCount: Int = 0,
    @Json(name = "items") val items: List<GitHubRepoDto> = emptyList()
)

@JsonClass(generateAdapter = true)
data class GitHubUserProfileDto(
    @Json(name = "login") val login: String = "",
    @Json(name = "name") val name: String? = null,
    @Json(name = "avatar_url") val avatarUrl: String = "",
    @Json(name = "html_url") val htmlUrl: String = "",
    @Json(name = "bio") val bio: String? = null,
    @Json(name = "company") val company: String? = null,
    @Json(name = "location") val location: String? = null,
    @Json(name = "public_repos") val publicRepos: Int = 0,
    @Json(name = "followers") val followers: Int = 0,
    @Json(name = "following") val following: Int = 0
)

interface GitHubApiService {
    @GET("search/repositories")
    suspend fun searchRepositories(
        @Query("q") query: String,
        @Query("sort") sort: String = "stars",
        @Query("order") order: String = "desc",
        @Query("per_page") perPage: Int = 20
    ): GitHubSearchResponse

    @GET("users/{username}")
    suspend fun getUserProfile(
        @Path("username") username: String
    ): GitHubUserProfileDto

    @GET("users/{username}/repos")
    suspend fun getUserRepositories(
        @Path("username") username: String,
        @Query("sort") sort: String = "updated",
        @Query("per_page") perPage: Int = 25
    ): List<GitHubRepoDto>
}

data class GitHubUserBundle(
    val profile: GitHubUserProfileDto,
    val repos: List<GitHubRepoDto>
)

class GitHubRepository(
    private val api: GitHubApiService = createDefaultApi()
) {
    suspend fun searchOpenSourceRepos(
        query: String,
        sort: String = "stars"
    ): Result<List<GitHubRepoDto>> {
        val trimmed = query.trim()
        if (trimmed.isEmpty()) {
            return Result.failure(IllegalArgumentException("Search query cannot be empty."))
        }
        return try {
            val response = api.searchRepositories(query = trimmed, sort = sort)
            Result.success(response.items)
        } catch (e: CancellationException) {
            throw e
        } catch (e: HttpException) {
            Result.failure(Exception(formatGitHubHttpError(e, "Repository search")))
        } catch (e: IOException) {
            Result.failure(Exception("Unable to reach GitHub API. Check your internet connection."))
        } catch (e: Exception) {
            Result.failure(Exception(e.localizedMessage ?: "Failed to load GitHub repositories."))
        }
    }

    suspend fun fetchUserPortfolio(username: String): Result<GitHubUserBundle> {
        val cleanUsername = username.trim().removePrefix("@")
        if (!Regex("^[a-zA-Z0-9](?:[a-zA-Z0-9-]{0,37}[a-zA-Z0-9])?$").matches(cleanUsername)) {
            return Result.failure(IllegalArgumentException("Enter a valid GitHub username (letters, digits, hyphens)."))
        }
        return try {
            val profile = api.getUserProfile(cleanUsername)
            val repos = api.getUserRepositories(cleanUsername)
            Result.success(GitHubUserBundle(profile = profile, repos = repos))
        } catch (e: CancellationException) {
            throw e
        } catch (e: HttpException) {
            val message = if (e.code() == 404) {
                "GitHub user '$cleanUsername' was not found."
            } else {
                formatGitHubHttpError(e, "GitHub profile lookup")
            }
            Result.failure(Exception(message))
        } catch (e: IOException) {
            Result.failure(Exception("Unable to reach GitHub API. Check your internet connection."))
        } catch (e: Exception) {
            Result.failure(Exception(e.localizedMessage ?: "Failed to fetch GitHub profile."))
        }
    }

    private fun formatGitHubHttpError(e: HttpException, action: String): String = when (e.code()) {
        403, 429 -> "$action temporarily rate-limited by GitHub's public API. Please wait a minute and retry."
        404 -> "Requested GitHub resource was not found."
        422 -> "GitHub rejected the search query syntax. Try simpler keywords."
        else -> "$action failed (HTTP ${e.code()})."
    }

    companion object {
        private fun createDefaultApi(): GitHubApiService {
            val client = OkHttpClient.Builder()
                .connectTimeout(15, TimeUnit.SECONDS)
                .readTimeout(20, TimeUnit.SECONDS)
                .addInterceptor { chain ->
                    val req = chain.request().newBuilder()
                        .header("Accept", "application/vnd.github+json")
                        .header("X-GitHub-Api-Version", "2022-11-28")
                        .header("User-Agent", "CareerHub-Android-App")
                        .build()
                    chain.proceed(req)
                }
                .build()

            val moshi = Moshi.Builder()
                .addLast(KotlinJsonAdapterFactory())
                .build()

            return Retrofit.Builder()
                .baseUrl("https://api.github.com/")
                .client(client)
                .addConverterFactory(MoshiConverterFactory.create(moshi))
                .build()
                .create(GitHubApiService::class.java)
        }
    }
}
