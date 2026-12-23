package com.finbooks.common.exception;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.assertj.MockMvcTester;
import org.springframework.test.web.servlet.assertj.MvcTestResult;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RestController;

import jakarta.validation.Valid;
import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;

/**
 * Checks that every kind of error comes back in the same Problem Details shape.
 *
 * @WebMvcTest starts only the web layer (controllers, advice, JSON) — no database —
 * so these tests are fast and do not need PostgreSQL. A small controller that
 * exists only in this test throws each kind of error on purpose.
 */
@WebMvcTest(controllers = GlobalExceptionHandlerTest.ErrorTriggerController.class)
// Web layer only: security filters are left out here and tested with the whole app in security/.
@AutoConfigureMockMvc(addFilters = false)
@Import(GlobalExceptionHandlerTest.ErrorTriggerController.class)
class GlobalExceptionHandlerTest {

    @Autowired
    private MockMvcTester mvc;

    @RestController
    static class ErrorTriggerController {

        record CreateRequest(@NotBlank String name, @Email String email) {
        }

        @GetMapping("/test/not-found")
        String notFound() {
            throw new ResourceNotFoundException("Customer", 42);
        }

        @GetMapping("/test/conflict")
        String conflict() {
            throw new ConflictException("A customer with this email already exists");
        }

        @GetMapping("/test/unexpected")
        String unexpected() {
            throw new IllegalStateException("internal detail that must not leak");
        }

        @PostMapping("/test/validate")
        String validate(@Valid @RequestBody CreateRequest request) {
            return "ok";
        }
    }

    @Test
    void resourceNotFoundBecomes404() {
        MvcTestResult result = mvc.get().uri("/test/not-found").exchange();

        assertThat(result).hasStatus(HttpStatus.NOT_FOUND)
                .hasContentType(MediaType.APPLICATION_PROBLEM_JSON);
        assertThat(result).bodyJson().extractingPath("$.title").isEqualTo("Resource not found");
        assertThat(result).bodyJson().extractingPath("$.detail").isEqualTo("Customer with id 42 was not found");
        assertThat(result).bodyJson().extractingPath("$.status").isEqualTo(404);
    }

    @Test
    void conflictBecomes409() {
        MvcTestResult result = mvc.get().uri("/test/conflict").exchange();

        assertThat(result).hasStatus(HttpStatus.CONFLICT);
        assertThat(result).bodyJson().extractingPath("$.detail")
                .isEqualTo("A customer with this email already exists");
    }

    @Test
    void unexpectedErrorBecomes500WithoutLeakingDetails() {
        MvcTestResult result = mvc.get().uri("/test/unexpected").exchange();

        assertThat(result).hasStatus(HttpStatus.INTERNAL_SERVER_ERROR);
        assertThat(result).bodyJson().extractingPath("$.detail")
                .isEqualTo("An unexpected error occurred. Please try again later.");
        assertThat(result).bodyText()
                .doesNotContain("internal detail that must not leak")
                .doesNotContain("IllegalStateException")
                .doesNotContain("trace");
    }

    @Test
    void invalidBodyBecomes400WithFieldErrors() {
        MvcTestResult result = mvc.post().uri("/test/validate")
                .contentType(MediaType.APPLICATION_JSON)
                .content("""
                        {"name": "", "email": "not-an-email"}
                        """)
                .exchange();

        assertThat(result).hasStatus(HttpStatus.BAD_REQUEST);
        assertThat(result).bodyJson().extractingPath("$.title").isEqualTo("Validation failed");
        assertThat(result).bodyJson().extractingPath("$.fieldErrors.name").isEqualTo("must not be blank");
        assertThat(result).bodyJson().extractingPath("$.fieldErrors.email")
                .isEqualTo("must be a well-formed email address");
    }

    @Test
    void malformedJsonBecomes400() {
        MvcTestResult result = mvc.post().uri("/test/validate")
                .contentType(MediaType.APPLICATION_JSON)
                .content("{ this is not json")
                .exchange();

        assertThat(result).hasStatus(HttpStatus.BAD_REQUEST);
        assertThat(result).bodyJson().extractingPath("$.status").isEqualTo(400);
    }

    @Test
    void wrongHttpMethodBecomes405() {
        MvcTestResult result = mvc.delete().uri("/test/not-found").exchange();

        assertThat(result).hasStatus(HttpStatus.METHOD_NOT_ALLOWED);
        assertThat(result).bodyJson().extractingPath("$.status").isEqualTo(405);
    }

    @Test
    void unknownUrlBecomes404() {
        MvcTestResult result = mvc.get().uri("/api/does-not-exist").exchange();

        assertThat(result).hasStatus(HttpStatus.NOT_FOUND);
        assertThat(result).bodyJson().extractingPath("$.status").isEqualTo(404);
    }
}
