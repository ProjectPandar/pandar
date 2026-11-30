package zip.iptables.pandar.android.data.remote

import okhttp3.MultipartBody
import okhttp3.RequestBody
import retrofit2.Response
import retrofit2.http.Body
import retrofit2.http.DELETE
import retrofit2.http.GET
import retrofit2.http.Multipart
import retrofit2.http.PATCH
import retrofit2.http.POST
import retrofit2.http.Part
import retrofit2.http.PartMap
import retrofit2.http.Path
import retrofit2.http.Query
import zip.iptables.pandar.android.data.remote.dto.AgentCredentialRotateResponseDto
import zip.iptables.pandar.android.data.remote.dto.AgentDto
import zip.iptables.pandar.android.data.remote.dto.AgentPairingResponseDto
import zip.iptables.pandar.android.data.remote.dto.AgentsListDto
import zip.iptables.pandar.android.data.remote.dto.ArtifactMetadataPreviewResponseDto
import zip.iptables.pandar.android.data.remote.dto.AuditEventListResponseDto
import zip.iptables.pandar.android.data.remote.dto.AuthStatusResponseDto
import zip.iptables.pandar.android.data.remote.dto.CameraTouchRequestDto
import zip.iptables.pandar.android.data.remote.dto.ClearJobsOutcomeDto
import zip.iptables.pandar.android.data.remote.dto.CommandResponseDto
import zip.iptables.pandar.android.data.remote.dto.CreateAgentPairingRequestDto
import zip.iptables.pandar.android.data.remote.dto.CreateJoinLinkRequestDto
import zip.iptables.pandar.android.data.remote.dto.CreateTenantTokenRequestDto
import zip.iptables.pandar.android.data.remote.dto.DiagnosePrinterRequestDto
import zip.iptables.pandar.android.data.remote.dto.DiscoverPrintersRequestDto
import zip.iptables.pandar.android.data.remote.dto.JobDto
import zip.iptables.pandar.android.data.remote.dto.JobListDto
import zip.iptables.pandar.android.data.remote.dto.JoinLinkListResponseDto
import zip.iptables.pandar.android.data.remote.dto.JoinLinkResponseDto
import zip.iptables.pandar.android.data.remote.dto.JoinLinkWithPlaintextResponseDto
import zip.iptables.pandar.android.data.remote.dto.LinkPrinterRequestDto
import zip.iptables.pandar.android.data.remote.dto.MobileTicketExchangeRequest
import zip.iptables.pandar.android.data.remote.dto.MobileTicketExchangeResponse
import zip.iptables.pandar.android.data.remote.dto.PrinterControlRequest
import zip.iptables.pandar.android.data.remote.dto.PrinterDto
import zip.iptables.pandar.android.data.remote.dto.PrinterListDto
import zip.iptables.pandar.android.data.remote.dto.RecoveryReasonRequestDto
import zip.iptables.pandar.android.data.remote.dto.ReprintJobRequestDto
import zip.iptables.pandar.android.data.remote.dto.RotateTenantTokenRequestDto
import zip.iptables.pandar.android.data.remote.dto.RotatedTenantTokenResponseDto
import zip.iptables.pandar.android.data.remote.dto.TenantResponseDto
import zip.iptables.pandar.android.data.remote.dto.TenantTokenListResponseDto
import zip.iptables.pandar.android.data.remote.dto.TenantTokenWithPlaintextResponseDto
import zip.iptables.pandar.android.data.remote.dto.UpdatePrinterRequestDto
import zip.iptables.pandar.android.data.remote.dto.UpdateTenantRequestDto
import zip.iptables.pandar.android.data.remote.dto.UpdateUserRoleRequestDto
import zip.iptables.pandar.android.data.remote.dto.UserListResponseDto
import zip.iptables.pandar.android.data.remote.dto.UserResponseDto
import zip.iptables.pandar.android.data.remote.dto.WhoamiResponseDto

interface PandarApi {

    @GET("api/v1/auth/status")
    suspend fun authStatus(): AuthStatusResponseDto

    @GET("api/v1/auth/whoami")
    suspend fun whoami(): WhoamiResponseDto

    @POST("api/v1/mobile/login-tickets/exchange")
    suspend fun exchangeMobileLoginTicket(@Body body: MobileTicketExchangeRequest): MobileTicketExchangeResponse

    @PATCH("api/v1/tenants/{tenant}")
    suspend fun updateTenant(
        @Path("tenant") tenant: String,
        @Body body: UpdateTenantRequestDto,
    ): TenantResponseDto

    @GET("api/v1/tenants/{tenant}/printers")
    suspend fun listPrinters(@Path("tenant") tenant: String): PrinterListDto

    @GET("api/v1/tenants/{tenant}/printers/{printer}")
    suspend fun getPrinter(@Path("tenant") tenant: String, @Path("printer") printer: String): PrinterDto

    @PATCH("api/v1/tenants/{tenant}/printers/{printer}")
    suspend fun updatePrinter(
        @Path("tenant") tenant: String,
        @Path("printer") printer: String,
        @Body body: UpdatePrinterRequestDto,
    ): PrinterDto

    @DELETE("api/v1/tenants/{tenant}/printers/{printer}")
    suspend fun deletePrinter(
        @Path("tenant") tenant: String,
        @Path("printer") printer: String,
    ): PrinterDto

    @POST("api/v1/tenants/{tenant}/printers/{printer}/materials:refresh")
    suspend fun refreshPrinterMaterials(
        @Path("tenant") tenant: String,
        @Path("printer") printer: String,
    ): CommandResponseDto

    @POST("api/v1/tenants/{tenant}/printers/{printer}/cameras/{camera}/touch")
    suspend fun sendCameraTouch(
        @Path("tenant") tenant: String,
        @Path("printer") printer: String,
        @Path("camera") camera: String,
        @Body body: CameraTouchRequestDto,
    ): Response<Unit>

    @GET("api/v1/tenants/{tenant}/agents")
    suspend fun listAgents(@Path("tenant") tenant: String): AgentsListDto

    @DELETE("api/v1/tenants/{tenant}/agents/{agent}")
    suspend fun deleteAgent(
        @Path("tenant") tenant: String,
        @Path("agent") agent: String,
    ): AgentDto

    @POST("api/v1/tenants/{tenant}/agent-pairings")
    suspend fun createAgentPairing(
        @Path("tenant") tenant: String,
        @Body body: CreateAgentPairingRequestDto,
    ): AgentPairingResponseDto

    @POST("api/v1/tenants/{tenant}/agents/{agent}/credential:rotate")
    suspend fun rotateAgentCredential(
        @Path("tenant") tenant: String,
        @Path("agent") agent: String,
    ): AgentCredentialRotateResponseDto

    @POST("api/v1/tenants/{tenant}/agents/{agent}/refresh-printers")
    suspend fun refreshAgentPrinters(
        @Path("tenant") tenant: String,
        @Path("agent") agent: String,
    ): CommandResponseDto

    @POST("api/v1/tenants/{tenant}/agents/{agent}/discover-printers")
    suspend fun discoverPrinters(
        @Path("tenant") tenant: String,
        @Path("agent") agent: String,
        @Body body: DiscoverPrintersRequestDto,
    ): CommandResponseDto

    @POST("api/v1/tenants/{tenant}/agents/{agent}/diagnose-printer")
    suspend fun diagnosePrinter(
        @Path("tenant") tenant: String,
        @Path("agent") agent: String,
        @Body body: DiagnosePrinterRequestDto,
    ): CommandResponseDto

    @POST("api/v1/tenants/{tenant}/agents/{agent}/link-printer")
    suspend fun linkPrinter(
        @Path("tenant") tenant: String,
        @Path("agent") agent: String,
        @Body body: LinkPrinterRequestDto,
    ): CommandResponseDto

    @GET("api/v1/tenants/{tenant}/jobs")
    suspend fun listJobs(@Path("tenant") tenant: String): JobListDto

    @DELETE("api/v1/tenants/{tenant}/jobs")
    suspend fun clearJobs(@Path("tenant") tenant: String): ClearJobsOutcomeDto

    @DELETE("api/v1/tenants/{tenant}/jobs/{job}")
    suspend fun deleteJob(
        @Path("tenant") tenant: String,
        @Path("job") job: String,
    ): Response<Unit>

    @Multipart
    @POST("api/v1/tenants/{tenant}/artifact-metadata-preview")
    suspend fun previewArtifactMetadata(
        @Path("tenant") tenant: String,
        @Part file: MultipartBody.Part,
        @PartMap fields: Map<String, @JvmSuppressWildcards RequestBody>,
    ): ArtifactMetadataPreviewResponseDto

    @Multipart
    @POST("api/v1/tenants/{tenant}/printers/{printer}/jobs")
    suspend fun createJob(
        @Path("tenant") tenant: String,
        @Path("printer") printer: String,
        @Part file: MultipartBody.Part,
        @PartMap fields: Map<String, @JvmSuppressWildcards RequestBody>,
    ): JobDto

    @GET("api/v1/tenants/{tenant}/commands/{command}")
    suspend fun getCommand(
        @Path("tenant") tenant: String,
        @Path("command") command: String,
    ): CommandResponseDto

    @POST("api/v1/tenants/{tenant}/printers/{printer}/controls")
    suspend fun control(
        @Path("tenant") tenant: String,
        @Path("printer") printer: String,
        @Body body: PrinterControlRequest,
    ): CommandResponseDto

    @POST("api/v1/tenants/{tenant}/jobs/{job}/retry-dispatch")
    suspend fun retryDispatch(
        @Path("tenant") tenant: String,
        @Path("job") job: String,
        @Body body: RecoveryReasonRequestDto,
    ): JobDto

    @POST("api/v1/tenants/{tenant}/jobs/{job}/reprint")
    suspend fun reprint(
        @Path("tenant") tenant: String,
        @Path("job") job: String,
        @Body body: ReprintJobRequestDto,
    ): JobDto

    @GET("api/v1/tenants/{tenant}/users")
    suspend fun listUsers(@Path("tenant") tenant: String): UserListResponseDto

    @PATCH("api/v1/tenants/{tenant}/users/{user}/role")
    suspend fun updateUserRole(
        @Path("tenant") tenant: String,
        @Path("user") user: String,
        @Body body: UpdateUserRoleRequestDto,
    ): UserResponseDto

    @DELETE("api/v1/tenants/{tenant}/users/{user}")
    suspend fun removeUser(
        @Path("tenant") tenant: String,
        @Path("user") user: String,
    ): UserResponseDto

    @GET("api/v1/tenants/{tenant}/join-links")
    suspend fun listJoinLinks(@Path("tenant") tenant: String): JoinLinkListResponseDto

    @POST("api/v1/tenants/{tenant}/join-links")
    suspend fun createJoinLink(
        @Path("tenant") tenant: String,
        @Body body: CreateJoinLinkRequestDto,
    ): JoinLinkWithPlaintextResponseDto

    @DELETE("api/v1/tenants/{tenant}/join-links/{link}")
    suspend fun revokeJoinLink(
        @Path("tenant") tenant: String,
        @Path("link") link: String,
    ): JoinLinkResponseDto

    @GET("api/v1/tenants/{tenant}/tenant-tokens")
    suspend fun listTenantTokens(@Path("tenant") tenant: String): TenantTokenListResponseDto

    @POST("api/v1/tenants/{tenant}/tenant-tokens")
    suspend fun createTenantToken(
        @Path("tenant") tenant: String,
        @Body body: CreateTenantTokenRequestDto,
    ): TenantTokenWithPlaintextResponseDto

    @POST("api/v1/tenants/{tenant}/tenant-tokens/{token}/rotate")
    suspend fun rotateTenantToken(
        @Path("tenant") tenant: String,
        @Path("token") token: String,
        @Body body: RotateTenantTokenRequestDto,
    ): RotatedTenantTokenResponseDto

    @DELETE("api/v1/tenants/{tenant}/tenant-tokens/{token}")
    suspend fun revokeTenantToken(
        @Path("tenant") tenant: String,
        @Path("token") token: String,
    ): Response<Unit>

    @GET("api/v1/tenants/{tenant}/audit-events")
    suspend fun listAuditEvents(
        @Path("tenant") tenant: String,
        @Query("limit") limit: Int = 30,
    ): AuditEventListResponseDto
}
