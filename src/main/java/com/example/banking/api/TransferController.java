package com.example.banking.api;

import com.example.banking.api.dto.TransferRequest;
import com.example.banking.api.dto.TransferResponse;
import com.example.banking.api.error.ApiError;
import com.example.banking.api.mapper.TransferMapper;
import com.example.banking.security.AuthUser;
import com.example.banking.service.TransferResult;
import com.example.banking.service.TransferService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.enums.ParameterIn;
import io.swagger.v3.oas.annotations.media.Content;
import io.swagger.v3.oas.annotations.media.Schema;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.responses.ApiResponses;
import io.swagger.v3.oas.annotations.tags.Tag;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import javax.validation.Valid;
import javax.validation.constraints.Pattern;
import javax.validation.constraints.Size;

@RestController
@RequestMapping("/api/v1/transfers")
@Validated
@Tag(name = "Transfers")
public class TransferController {

    private final TransferService transferService;
    private final TransferMapper transferMapper;

    public TransferController(TransferService transferService, TransferMapper transferMapper) {
        this.transferService = transferService;
        this.transferMapper = transferMapper;
    }

    @PostMapping(consumes = MediaType.APPLICATION_JSON_VALUE,
            produces = MediaType.APPLICATION_JSON_VALUE)
    @Operation(summary = "Transfer money to another user", operationId = "createTransfer",
            description = "The sender is always the authenticated user. Debit and credit are atomic. "
                    + "The optional Idempotency-Key makes retries safe: same key and payload returns "
                    + "the original transfer with replayed=true (HTTP 200); same key with a different "
                    + "payload returns 409. Without a key, every request is a new transfer.")
    @ApiResponses({
            @ApiResponse(responseCode = "201", description = "Transfer completed"),
            @ApiResponse(responseCode = "200", description = "Idempotent replay of a completed transfer"),
            @ApiResponse(responseCode = "400", description = "Validation error or self-transfer",
                    content = @Content(schema = @Schema(implementation = ApiError.class))),
            @ApiResponse(responseCode = "401", description = "Authentication required",
                    content = @Content(schema = @Schema(implementation = ApiError.class))),
            @ApiResponse(responseCode = "404", description = "Recipient not found",
                    content = @Content(schema = @Schema(implementation = ApiError.class))),
            @ApiResponse(responseCode = "409", description = "Insufficient funds or idempotency conflict",
                    content = @Content(schema = @Schema(implementation = ApiError.class))),
            @ApiResponse(responseCode = "500", description = "Unexpected server error",
                    content = @Content(schema = @Schema(implementation = ApiError.class)))
    })
    public ResponseEntity<TransferResponse> createTransfer(
            @AuthenticationPrincipal AuthUser authUser,
            @Valid @RequestBody TransferRequest request,
            @Parameter(name = "Idempotency-Key", in = ParameterIn.HEADER, required = false,
                    description = "Optional explicit client key (1-64 printable characters); "
                            + "the only deduplication signal.",
                    example = "transfer-2026-12-01-001")
            @RequestHeader(value = "Idempotency-Key", required = false)
            @Size(min = 1, max = 64)
            @Pattern(regexp = "[\\x20-\\x7E]+")
            String idempotencyKey) {
        TransferResult result = transferService.createTransfer(
                authUser.getId(), request, idempotencyKey);
        TransferResponse response = transferMapper.toResponse(
                result.getTransfer(), result.isReplayed());
        HttpStatus status = result.isReplayed() ? HttpStatus.OK : HttpStatus.CREATED;
        return ResponseEntity.status(status).body(response);
    }
}
