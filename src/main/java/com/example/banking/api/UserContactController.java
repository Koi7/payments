package com.example.banking.api;

import com.example.banking.api.dto.EmailContactResponse;
import com.example.banking.api.dto.EmailRequest;
import com.example.banking.api.dto.PhoneContactResponse;
import com.example.banking.api.dto.PhoneRequest;
import com.example.banking.api.error.ApiError;
import com.example.banking.security.AuthUser;
import com.example.banking.service.UserContactService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.media.Content;
import io.swagger.v3.oas.annotations.media.Schema;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.responses.ApiResponses;
import io.swagger.v3.oas.annotations.tags.Tag;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

import javax.validation.Valid;
import javax.validation.constraints.Min;

@RestController
@RequestMapping("/api/v1/users/me")
@Validated
@Tag(name = "Contacts")
public class UserContactController {

    private final UserContactService userContactService;

    public UserContactController(UserContactService userContactService) {
        this.userContactService = userContactService;
    }

    @PostMapping(value = "/emails", consumes = MediaType.APPLICATION_JSON_VALUE,
            produces = MediaType.APPLICATION_JSON_VALUE)
    @ResponseStatus(HttpStatus.CREATED)
    @Operation(summary = "Add an email to the current user", operationId = "addEmail")
    @ApiResponses({
            @ApiResponse(responseCode = "201", description = "Email added"),
            @ApiResponse(responseCode = "400", description = "Invalid email",
                    content = @Content(schema = @Schema(implementation = ApiError.class))),
            @ApiResponse(responseCode = "401", description = "Authentication required",
                    content = @Content(schema = @Schema(implementation = ApiError.class))),
            @ApiResponse(responseCode = "409", description = "Email already in use",
                    content = @Content(schema = @Schema(implementation = ApiError.class)))
    })
    public EmailContactResponse addEmail(@AuthenticationPrincipal AuthUser authUser,
                                         @Valid @RequestBody EmailRequest request) {
        return userContactService.addEmail(authUser.getId(), request.getEmail());
    }

    @PutMapping(value = "/emails/{emailId}", consumes = MediaType.APPLICATION_JSON_VALUE,
            produces = MediaType.APPLICATION_JSON_VALUE)
    @Operation(summary = "Replace one of the current user's emails",
            operationId = "replaceEmail")
    @ApiResponses({
            @ApiResponse(responseCode = "200", description = "Email replaced"),
            @ApiResponse(responseCode = "400", description = "Invalid email",
                    content = @Content(schema = @Schema(implementation = ApiError.class))),
            @ApiResponse(responseCode = "401", description = "Authentication required",
                    content = @Content(schema = @Schema(implementation = ApiError.class))),
            @ApiResponse(responseCode = "404", description = "Email not found",
                    content = @Content(schema = @Schema(implementation = ApiError.class))),
            @ApiResponse(responseCode = "409", description = "Email already in use",
                    content = @Content(schema = @Schema(implementation = ApiError.class)))
    })
    public EmailContactResponse replaceEmail(
            @AuthenticationPrincipal AuthUser authUser,
            @Parameter(description = "Email contact id", example = "1")
            @PathVariable("emailId") @Min(1) Long emailId,
            @Valid @RequestBody EmailRequest request) {
        return userContactService.replaceEmail(
                authUser.getId(), emailId, request.getEmail());
    }

    @DeleteMapping("/emails/{emailId}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    @Operation(summary = "Delete one of the current user's emails",
            description = "The last remaining email cannot be deleted.",
            operationId = "deleteEmail")
    @ApiResponses({
            @ApiResponse(responseCode = "204", description = "Email deleted"),
            @ApiResponse(responseCode = "401", description = "Authentication required",
                    content = @Content(schema = @Schema(implementation = ApiError.class))),
            @ApiResponse(responseCode = "404", description = "Email not found",
                    content = @Content(schema = @Schema(implementation = ApiError.class))),
            @ApiResponse(responseCode = "409", description = "The last email cannot be deleted",
                    content = @Content(schema = @Schema(implementation = ApiError.class)))
    })
    public void deleteEmail(@AuthenticationPrincipal AuthUser authUser,
                            @Parameter(description = "Email contact id", example = "1")
                            @PathVariable("emailId") @Min(1) Long emailId) {
        userContactService.deleteEmail(authUser.getId(), emailId);
    }

    @PostMapping(value = "/phones", consumes = MediaType.APPLICATION_JSON_VALUE,
            produces = MediaType.APPLICATION_JSON_VALUE)
    @ResponseStatus(HttpStatus.CREATED)
    @Operation(summary = "Add a phone to the current user", operationId = "addPhone",
            description = "Accepts +7/8/7 formats with spaces, parentheses and hyphens; "
                    + "stores 7XXXXXXXXXX.")
    @ApiResponses({
            @ApiResponse(responseCode = "201", description = "Phone added"),
            @ApiResponse(responseCode = "400", description = "Invalid phone",
                    content = @Content(schema = @Schema(implementation = ApiError.class))),
            @ApiResponse(responseCode = "401", description = "Authentication required",
                    content = @Content(schema = @Schema(implementation = ApiError.class))),
            @ApiResponse(responseCode = "409", description = "Phone already in use",
                    content = @Content(schema = @Schema(implementation = ApiError.class)))
    })
    public PhoneContactResponse addPhone(@AuthenticationPrincipal AuthUser authUser,
                                         @Valid @RequestBody PhoneRequest request) {
        return userContactService.addPhone(authUser.getId(), request.getPhone());
    }

    @PutMapping(value = "/phones/{phoneId}", consumes = MediaType.APPLICATION_JSON_VALUE,
            produces = MediaType.APPLICATION_JSON_VALUE)
    @Operation(summary = "Replace one of the current user's phones",
            operationId = "replacePhone")
    @ApiResponses({
            @ApiResponse(responseCode = "200", description = "Phone replaced"),
            @ApiResponse(responseCode = "400", description = "Invalid phone",
                    content = @Content(schema = @Schema(implementation = ApiError.class))),
            @ApiResponse(responseCode = "401", description = "Authentication required",
                    content = @Content(schema = @Schema(implementation = ApiError.class))),
            @ApiResponse(responseCode = "404", description = "Phone not found",
                    content = @Content(schema = @Schema(implementation = ApiError.class))),
            @ApiResponse(responseCode = "409", description = "Phone already in use",
                    content = @Content(schema = @Schema(implementation = ApiError.class)))
    })
    public PhoneContactResponse replacePhone(
            @AuthenticationPrincipal AuthUser authUser,
            @Parameter(description = "Phone contact id", example = "1")
            @PathVariable("phoneId") @Min(1) Long phoneId,
            @Valid @RequestBody PhoneRequest request) {
        return userContactService.replacePhone(
                authUser.getId(), phoneId, request.getPhone());
    }

    @DeleteMapping("/phones/{phoneId}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    @Operation(summary = "Delete one of the current user's phones",
            description = "The last remaining phone cannot be deleted.",
            operationId = "deletePhone")
    @ApiResponses({
            @ApiResponse(responseCode = "204", description = "Phone deleted"),
            @ApiResponse(responseCode = "401", description = "Authentication required",
                    content = @Content(schema = @Schema(implementation = ApiError.class))),
            @ApiResponse(responseCode = "404", description = "Phone not found",
                    content = @Content(schema = @Schema(implementation = ApiError.class))),
            @ApiResponse(responseCode = "409", description = "The last phone cannot be deleted",
                    content = @Content(schema = @Schema(implementation = ApiError.class)))
    })
    public void deletePhone(@AuthenticationPrincipal AuthUser authUser,
                            @Parameter(description = "Phone contact id", example = "1")
                            @PathVariable("phoneId") @Min(1) Long phoneId) {
        userContactService.deletePhone(authUser.getId(), phoneId);
    }
}
