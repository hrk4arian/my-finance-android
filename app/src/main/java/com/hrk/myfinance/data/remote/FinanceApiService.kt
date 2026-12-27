package com.hrk.myfinance.data.remote

import com.hrk.myfinance.data.remote.dto.AccountAttachmentDto
import com.hrk.myfinance.data.remote.dto.AccountDto
import com.hrk.myfinance.data.remote.dto.AttachFileResponse
import com.hrk.myfinance.data.remote.dto.BhavcopyUploadResponse
import com.hrk.myfinance.data.remote.dto.CategoryDto
import com.hrk.myfinance.data.remote.dto.ConsolidatedPortfolioResponse
import com.hrk.myfinance.data.remote.dto.CurrencyDto
import com.hrk.myfinance.data.remote.dto.DeviceVerifyResponse
import com.hrk.myfinance.data.remote.dto.HealthResponse
import com.hrk.myfinance.data.remote.dto.InvestmentCreateRequest
import com.hrk.myfinance.data.remote.dto.InvestmentHistoryDto
import com.hrk.myfinance.data.remote.dto.LedgerReportRowDto
import com.hrk.myfinance.data.remote.dto.LivePriceDto
import com.hrk.myfinance.data.remote.dto.MarketIndicesResponse
import com.hrk.myfinance.data.remote.dto.StatusResponse
import com.hrk.myfinance.data.remote.dto.TagDto
import com.hrk.myfinance.data.remote.dto.TransactionCreateRequest
import com.hrk.myfinance.data.remote.dto.TransactionCreateResponse
import com.hrk.myfinance.data.remote.dto.TransactionDto
import com.hrk.myfinance.data.remote.dto.UnifiedLedgerDto
import okhttp3.MultipartBody
import okhttp3.RequestBody
import okhttp3.ResponseBody
import retrofit2.Response
import retrofit2.http.Body
import retrofit2.http.DELETE
import retrofit2.http.GET
import retrofit2.http.Header
import retrofit2.http.Multipart
import retrofit2.http.POST
import retrofit2.http.PUT
import retrofit2.http.Part
import retrofit2.http.Path
import retrofit2.http.Query
import retrofit2.http.Streaming
import retrofit2.http.Url

interface FinanceApiService {

    @GET("/health")
    suspend fun health(
        @Query("db_name") dbName: String,
    ): Response<HealthResponse>

    @GET("/settings/device-keys/verify")
    suspend fun verifyDeviceKey(
        @Header("X-Device-Key") deviceKey: String,
    ): Response<DeviceVerifyResponse>

    @GET("/settings/device-keys/auto-login")
    suspend fun tailscaleAutoLogin(): Response<DeviceVerifyResponse>

    @GET("/accounts")
    suspend fun getAccounts(
        @Header("X-Database-Name") dbName: String,
    ): Response<List<AccountDto>>

    @GET("/currencies")
    suspend fun getCurrencies(
        @Header("X-Database-Name") dbName: String,
    ): Response<List<CurrencyDto>>

    @GET("/categories")
    suspend fun getCategories(
        @Header("X-Database-Name") dbName: String,
    ): Response<List<CategoryDto>>

    @GET("/tags")
    suspend fun getTags(
        @Header("X-Database-Name") dbName: String,
    ): Response<List<TagDto>>

    @GET("/transactions/{accountId}")
    suspend fun getTransactions(
        @Header("X-Database-Name") dbName: String,
        @Path("accountId") accountId: Long,
        @Query("start_date") startDate: String? = null,
        @Query("end_date") endDate: String? = null,
    ): Response<List<TransactionDto>>

    @POST("/transactions")
    suspend fun createTransaction(
        @Header("X-Database-Name") dbName: String,
        @Body body: TransactionCreateRequest,
    ): Response<TransactionCreateResponse>

    @PUT("/transactions/{id}")
    suspend fun updateTransaction(
        @Header("X-Database-Name") dbName: String,
        @Path("id") id: Long,
        @Body body: TransactionCreateRequest,
    ): Response<StatusResponse>

    @DELETE("/transactions/{id}")
    suspend fun deleteTransaction(
        @Header("X-Database-Name") dbName: String,
        @Path("id") id: Long,
    ): Response<StatusResponse>

    @Multipart
    @POST("/transactions/{transactionId}/attach")
    suspend fun attachFile(
        @Header("X-Database-Name") dbName: String,
        @Path("transactionId") transactionId: Long,
        @Part document: MultipartBody.Part,
    ): Response<AttachFileResponse>

    @Multipart
    @POST("/transactions/attach-batch")
    suspend fun attachFileBatch(
        @Header("X-Database-Name") dbName: String,
        @Part("transaction_ids") transactionIds: RequestBody,
        @Part document: MultipartBody.Part,
    ): Response<AttachFileResponse>

    @GET("/ledgers")
    suspend fun getUnifiedLedgers(
        @Header("X-Database-Name") dbName: String,
    ): Response<List<UnifiedLedgerDto>>

    @GET("/reports/ledger")
    suspend fun getLedgerReport(
        @Header("X-Database-Name") dbName: String,
        @Query("name") name: String,
        @Query("start_date") startDate: String? = null,
        @Query("end_date") endDate: String? = null,
    ): Response<List<LedgerReportRowDto>>

    @GET("/reports/account-ledger/pdf")
    suspend fun downloadAccountLedgerPdf(
        @Header("X-Database-Name") dbName: String,
        @Query("db") dbQuery: String,
        @Query("account_name") accountName: String? = null,
        @Query("start_date") startDate: String? = null,
        @Query("end_date") endDate: String? = null,
        @Query("member") member: String? = null,
        @Query("search") search: String? = null,
        @Query("view_mode") viewMode: String = "net_expense",
    ): Response<ResponseBody>

    @GET("/reports/balance-sheet/pdf")
    suspend fun downloadBalanceSheetPdf(
        @Header("X-Database-Name") dbName: String,
        @Query("as_of_date") asOfDate: String? = null,
        @Query("valuation") valuation: String = "market",
    ): Response<ResponseBody>

    @GET("/reports/pnl/pdf")
    suspend fun downloadPnlPdf(
        @Header("X-Database-Name") dbName: String,
        @Query("start_date") startDate: String? = null,
        @Query("end_date") endDate: String? = null,
        @Query("tag") tag: String? = null,
    ): Response<ResponseBody>

    @GET("/reports/income-expense/pdf")
    suspend fun downloadIncomeExpensePdf(
        @Header("X-Database-Name") dbName: String,
        @Query("start_date") startDate: String? = null,
        @Query("end_date") endDate: String? = null,
        @Query("member") member: String? = null,
        @Query("report_type") reportType: String = "all",
        @Query("group_by") groupBy: String = "category",
        @Query("include_splits") includeSplits: Boolean = false,
    ): Response<ResponseBody>

    @GET("/reports/banking-register/pdf")
    suspend fun downloadBankingRegisterPdf(
        @Header("X-Database-Name") dbName: String,
        @Query("account_id") accountId: Long,
        @Query("db") dbQuery: String,
        @Query("start_date") startDate: String? = null,
        @Query("end_date") endDate: String? = null,
        @Query("search") search: String? = null,
        @Query("bw") bw: Boolean = true,
    ): Response<ResponseBody>

    @GET("/investments/consolidated")
    suspend fun getConsolidatedPortfolio(
        @Header("X-Database-Name") dbName: String,
    ): Response<ConsolidatedPortfolioResponse>

    @GET("/investments/indices")
    suspend fun getMarketIndices(
        @Header("X-Database-Name") dbName: String,
    ): Response<MarketIndicesResponse>

    @GET("/market-prices/live-prices")
    suspend fun getLivePrices(
        @Header("X-Database-Name") dbName: String,
    ): Response<Map<String, LivePriceDto>>

    @POST("/investments/refresh-yahoo")
    suspend fun refreshYahooPrices(
        @Header("X-Database-Name") dbName: String,
    ): Response<ResponseBody>

    @POST("/investments/refresh-prices")
    suspend fun refreshAmfiPrices(
        @Header("X-Database-Name") dbName: String,
    ): Response<ResponseBody>

    @POST("/market-prices/sync-screener")
    suspend fun syncScreenerNseMcp(
        @Header("X-Database-Name") dbName: String,
    ): Response<ResponseBody>

    @GET("/investments/history/{security}")
    suspend fun getSecurityHistory(
        @Header("X-Database-Name") dbName: String,
        @Path(value = "security", encoded = false) security: String,
        @Query("account_id") accountId: Long? = null,
    ): Response<List<InvestmentHistoryDto>>

    @GET("/investments/{accountId}")
    suspend fun getAccountInvestments(
        @Header("X-Database-Name") dbName: String,
        @Path("accountId") accountId: Long,
    ): Response<List<InvestmentHistoryDto>>

    @Multipart
    @POST("/bhavcopy-upload")
    suspend fun uploadBhavcopy(
        @Header("X-Database-Name") dbName: String,
        @Part file: MultipartBody.Part,
    ): Response<BhavcopyUploadResponse>

    @GET("/accounts/{accountId}/attachments")
    suspend fun getAccountAttachments(
        @Header("X-Database-Name") dbName: String,
        @Path("accountId") accountId: Long,
    ): Response<List<AccountAttachmentDto>>

    @Multipart
    @POST("/accounts/{accountId}/attachments")
    suspend fun uploadAccountAttachment(
        @Header("X-Database-Name") dbName: String,
        @Path("accountId") accountId: Long,
        @Part file: MultipartBody.Part,
    ): Response<StatusResponse>

    @POST("/investments")
    suspend fun createInvestment(
        @Header("X-Database-Name") dbName: String,
        @Body body: InvestmentCreateRequest,
    ): Response<StatusResponse>

    @Streaming
    @GET
    suspend fun downloadFileByUrl(
        @Header("X-Database-Name") dbName: String,
        @Url url: String,
        @Header("If-None-Match") ifNoneMatch: String? = null,
    ): Response<ResponseBody>

    @GET("/api/converters")
    suspend fun listConverters(
        @Header("X-Database-Name") dbName: String,
    ): Response<ResponseBody>

    @Multipart
    @POST("/api/parse-custom-script")
    suspend fun parseCustomScript(
        @Header("X-Database-Name") dbName: String,
        @Part("converter_name") converterName: RequestBody,
        @Part pdfFile: MultipartBody.Part,
    ): Response<ResponseBody>
}
