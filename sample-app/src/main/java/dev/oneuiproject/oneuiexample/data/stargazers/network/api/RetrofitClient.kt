package dev.oneuiproject.oneuiexample.data.stargazers.network.api

import com.sec.sesl.tester.BuildConfig
import okhttp3.OkHttpClient
import retrofit2.Retrofit
import retrofit2.converter.gson.GsonConverterFactory

object RetrofitClient {
    private const val BASE_URL = "https://api.github.com/"

    /**
     * To allow more than 60 requests per hour, you will need
     * to add custom GITHUB_ACCESS_TOKEN build config.
     * https://docs.github.com/en/rest/using-the-rest-api/rate-limits-for-the-rest-api
     */
    private val client = OkHttpClient.Builder()
        .addInterceptor { chain ->
            val requestBuilder = chain.request().newBuilder()
            if (BuildConfig.GITHUB_ACCESS_TOKEN.isNotEmpty()) {
                requestBuilder.addHeader("Authorization", "Bearer ${BuildConfig.GITHUB_ACCESS_TOKEN}")
            }
            chain.proceed(requestBuilder.build())
        }
        .build()

    @JvmStatic
    val instance: GitHubService by lazy {
        Retrofit.Builder()
            .baseUrl(BASE_URL)
            .client(client)
            .addConverterFactory(GsonConverterFactory.create())
            .build()
            .create(GitHubService::class.java)
    }
}
