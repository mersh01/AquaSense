package com.aquasense.shared.exception;

import jakarta.servlet.http.HttpServletRequest;
import org.springframework.http.HttpStatus;
import org.springframework.http.ProblemDetail;
import org.springframework.http.ResponseEntity;

import java.net.URI;
import java.util.Locale;
import java.util.Map;

public final class ApiProblems {

    private ApiProblems() {
    }

    public static ResponseEntity<ProblemDetail> entity(
            HttpStatus status, String typeSuffix, String detail, HttpServletRequest request) {
        return entity(status, typeSuffix, codeFromType(typeSuffix), detail, Map.of(), request);
    }

    public static ResponseEntity<ProblemDetail> entity(
            HttpStatus status,
            String typeSuffix,
            String code,
            String detail,
            Map<String, ?> parameters,
            HttpServletRequest request) {
        ProblemDetail problem = ProblemDetail.forStatusAndDetail(status, detail);
        problem.setTitle(status.getReasonPhrase());
        if (typeSuffix != null) {
            problem.setType(URI.create("https://api.aquasense.local/problems/" + typeSuffix));
        }
        if (request != null) {
            problem.setInstance(URI.create(request.getRequestURI()));
        }
        enrich(problem, code, parameters);
        return ResponseEntity.status(status).body(problem);
    }

    public static ProblemDetail enrich(ProblemDetail problem, String code, Map<String, ?> parameters) {
        problem.setProperty("code", code);
        problem.setProperty("message", problem.getDetail());
        problem.setProperty("parameters", parameters == null ? Map.of() : parameters);
        return problem;
    }

    public static String codeFromType(String typeSuffix) {
        if (typeSuffix == null || typeSuffix.isBlank()) {
            return "DOMAIN_ERROR";
        }
        return typeSuffix.replace('.', '_').replace('-', '_').toUpperCase(Locale.ROOT);
    }
}
