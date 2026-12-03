package com.example.banking.api;

import com.example.banking.api.dto.PageResponse;
import com.example.banking.api.dto.PublicUserResponse;
import com.example.banking.api.dto.UserProfileResponse;
import com.example.banking.api.error.ApiError;
import com.example.banking.security.AuthUser;
import com.example.banking.service.UserSearchService;
import com.example.banking.service.UserService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.media.Content;
import io.swagger.v3.oas.annotations.media.Schema;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.responses.ApiResponses;
import io.swagger.v3.oas.annotations.tags.Tag;
import org.springframework.http.MediaType;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import javax.validation.constraints.Email;
import javax.validation.constraints.Max;
import javax.validation.constraints.Min;
import javax.validation.constraints.Size;
import java.time.LocalDate;

@RestController
@RequestMapping("/api/v1/users")
@Validated
@Tag(name = "Users")
public class UserController {

    private final UserService userService;
    private final UserSearchService userSearchService;

    public UserController(UserService userService, UserSearchService userSearchService) {
        this.userService = userService;
        this.userSearchService = userSearchService;
    }

    @GetMapping(value = "/me", produces = MediaType.APPLICATION_JSON_VALUE)
    @Operation(summary = "Get the current user's profile with balance", operationId = "getMyProfile",
            description = "The user is resolved from the JWT. Balance is visible only to its owner.")
    @ApiResponses({
            @ApiResponse(responseCode = "200", description = "Current user's profile"),
            @ApiResponse(responseCode = "401", description = "Authentication required",
                    content = @Content(schema = @Schema(implementation = ApiError.class))),
            @ApiResponse(responseCode = "500", description = "Unexpected server error",
                    content = @Content(schema = @Schema(implementation = ApiError.class)))
    })
    public UserProfileResponse getMyProfile(@AuthenticationPrincipal AuthUser authUser) {
        return userService.getMyProfile(authUser.getId());
    }

    @GetMapping(produces = MediaType.APPLICATION_JSON_VALUE)
    @Operation(summary = "Search users with filters and pagination", operationId = "searchUsers",
            description = "Any authenticated user may search any user. Filters are combined with AND. "
                    + "dateOfBirth is strict (date_of_birth > value), phone and email are exact after "
                    + "normalization, and name is a case-sensitive prefix (LIKE 'text%'); % and _ are "
                    + "literal characters. The response never contains balances.")
    @ApiResponses({
            @ApiResponse(responseCode = "200", description = "One page of matching users"),
            @ApiResponse(responseCode = "400", description = "Invalid filter or pagination",
                    content = @Content(schema = @Schema(implementation = ApiError.class))),
            @ApiResponse(responseCode = "401", description = "Authentication required",
                    content = @Content(schema = @Schema(implementation = ApiError.class)))
    })
    public PageResponse<PublicUserResponse> searchUsers(
            @Parameter(description = "Return users born strictly after this date "
                    + "(YYYY-MM-DD or DD.MM.YYYY)", example = "1990-01-01")
            @RequestParam(value = "dateOfBirth", required = false) LocalDate dateOfBirth,
            @Parameter(description = "Exact phone after normalization to 7XXXXXXXXXX",
                    example = "79001112233")
            @RequestParam(value = "phone", required = false) @Size(max = 32) String phone,
            @Parameter(description = "Exact email, case-insensitive", example = "alice@example.com")
            @RequestParam(value = "email", required = false) @Email @Size(max = 200) String email,
            @Parameter(description = "Case-sensitive literal prefix", example = "Ali")
            @RequestParam(value = "name", required = false) @Size(min = 1, max = 500) String name,
            @Parameter(description = "Zero-based page number", example = "0")
            @RequestParam(value = "page", defaultValue = "0") @Min(0) int page,
            @Parameter(description = "Page size (1-100)", example = "20")
            @RequestParam(value = "size", defaultValue = "20") @Min(1) @Max(100) int size) {
        return userSearchService.search(name, dateOfBirth, phone, email, page, size);
    }

    @GetMapping(value = "/{userId}", produces = MediaType.APPLICATION_JSON_VALUE)
    @Operation(summary = "Get another user's public profile", operationId = "getPublicUser",
            description = "Public fields only; the balance is never included.")
    @ApiResponses({
            @ApiResponse(responseCode = "200", description = "Public profile"),
            @ApiResponse(responseCode = "401", description = "Authentication required",
                    content = @Content(schema = @Schema(implementation = ApiError.class))),
            @ApiResponse(responseCode = "404", description = "User not found",
                    content = @Content(schema = @Schema(implementation = ApiError.class)))
    })
    public PublicUserResponse getPublicUser(
            @Parameter(description = "User id", example = "2")
            @PathVariable("userId") @Min(1) Long userId) {
        return userService.getPublicUser(userId);
    }
}
