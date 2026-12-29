package com.segarinti.pos.network

import com.segarinti.pos.model.*
import retrofit2.http.*

interface SegarIntiApi {
    @POST("api.php?action=login")
    suspend fun login(@Body request: LoginRequest): LoginResponse

    @GET("api.php?action=init_sale")
    suspend fun initSale(): InitSaleResponse

    @GET("api.php?action=products")
    suspend fun getProducts(
        @Query("branch_id") branchId: String,
        @Query("q") query: String
    ): ProductsResponse

    @POST("api.php?action=save_sale")
    suspend fun saveSale(@Body request: SaveSaleRequest): SaveSaleResponse

    @GET("api.php?action=history_sales")
    suspend fun getHistorySales(
        @Query("from") fromDate: String,
        @Query("to") toDate: String,
        @Query("customer") customer: String
    ): HistorySalesResponse

    @GET("api.php?action=sale_detail")
    suspend fun getSaleDetail(@Query("id") idTransaksi: String): SaleDetailResponse
}
