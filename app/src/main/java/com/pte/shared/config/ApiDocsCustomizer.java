package com.pte.shared.config;

import io.swagger.v3.oas.models.Components;
import io.swagger.v3.oas.models.OpenAPI;
import io.swagger.v3.oas.models.Operation;
import io.swagger.v3.oas.models.media.Content;
import io.swagger.v3.oas.models.media.MediaType;
import io.swagger.v3.oas.models.media.Schema;
import io.swagger.v3.oas.models.responses.ApiResponse;
import io.swagger.v3.oas.models.responses.ApiResponses;
import io.swagger.v3.oas.models.tags.Tag;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springdoc.core.customizers.OpenApiCustomizer;
import org.springdoc.core.customizers.OperationCustomizer;
import org.springframework.beans.factory.config.YamlMapFactoryBean;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.core.annotation.AnnotatedElementUtils;
import org.springframework.core.io.ClassPathResource;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.stereotype.Component;
import org.springframework.util.AntPathMatcher;
import org.springframework.web.method.HandlerMethod;

/**
 * Fills in what springdoc cannot know on its own, so the docs stay readable and follow the code:
 * <ul>
 *   <li>a group per controller with a title and description ({@link ApiDocsTags});</li>
 *   <li>a summary from the method name when the method has none;</li>
 *   <li>who may call each endpoint, read from {@code @PreAuthorize} (also exposed as {@code x-roles});</li>
 *   <li>the error responses every endpoint can return, using the {@code ApiError} envelope.</li>
 * </ul>
 * It only reads annotations and the generated model; nothing here runs on a request.
 */
@Component
@ConditionalOnProperty(name = "springdoc.api-docs.enabled", havingValue = "true")
class ApiDocsCustomizer implements OperationCustomizer, OpenApiCustomizer {

    static final String X_ROLES = "x-roles";
    private static final String X_ACCESS = "x-access";
    private static final String X_EXPRESSION = "x-access-expression";
    private static final String ERROR_REF = "#/components/schemas/ApiError";

    private static final Pattern ROLE_CALL = Pattern.compile("has(?:Any)?Role\\(([^)]*)\\)");
    private static final Pattern QUOTED = Pattern.compile("'([A-Za-z_]+)'");

    // Mirrors PUBLIC_PATHS of identity SecurityConfig (a module "shared" must not import). Docs only: it decides
    // which endpoints are labelled "no sign-in needed". An endpoint with a role check is never labelled public.
    private static final List<String> PUBLIC_PATHS = List.of(
            "/api/v1/auth/login", "/api/v1/auth/refresh", "/api/v1/auth/logout",
            "/api/v1/auth/password-reset/request", "/api/v1/auth/password-reset/confirm",
            "/api/v1/auth/password-reset/validate",
            "/api/v1/applications", "/api/v1/plans", "/api/v1/webhooks/payos",
            "/api/v1/applications/questions",
            "/api/v1/public/locations/vietnam/provinces",
            "/api/v1/public/locations/vietnam/provinces/*/wards");
    private static final AntPathMatcher MATCHER = new AntPathMatcher();
    private static final Logger log = LoggerFactory.getLogger(ApiDocsCustomizer.class);

    /** "METHOD /path" to {summary, description}, from api-docs/operations.yml (hand-written, important endpoints). */
    private final Map<String, Map<String, String>> handWritten = loadHandWritten();

    @SuppressWarnings("unchecked")
    private static Map<String, Map<String, String>> loadHandWritten() {
        Map<String, Map<String, String>> entries = new HashMap<>();
        try {
            YamlMapFactoryBean yaml = new YamlMapFactoryBean();
            yaml.setResources(new ClassPathResource("api-docs/operations.yml"));
            Map<String, Object> raw = yaml.getObject();
            if (raw != null) {
                raw.forEach((key, value) -> entries.put(key, (Map<String, String>) value));
            }
        } catch (RuntimeException ex) {
            // Docs only: a typo in the YAML must never stop the application from starting.
            log.error("API docs: api-docs/operations.yml could not be read, hand-written texts are skipped", ex);
        }
        return entries;
    }

    @Override
    public Operation customize(Operation operation, HandlerMethod handlerMethod) {
        operation.setTags(List.of(ApiDocsTags.of(handlerMethod.getBeanType()).name()));
        if (operation.getSummary() == null || operation.getSummary().isBlank()) {
            operation.setSummary(humanize(handlerMethod.getMethod().getName()));
        }
        PreAuthorize rule = AnnotatedElementUtils.findMergedAnnotation(handlerMethod.getMethod(), PreAuthorize.class);
        if (rule == null) {
            rule = AnnotatedElementUtils.findMergedAnnotation(handlerMethod.getBeanType(), PreAuthorize.class);
        }
        if (rule != null) {
            readRule(operation, rule.value());
        }
        return operation;
    }

    private static void readRule(Operation operation, String expression) {
        List<String> roles = new ArrayList<>();
        Matcher call = ROLE_CALL.matcher(expression);
        while (call.find()) {
            Matcher role = QUOTED.matcher(call.group(1));
            while (role.find()) {
                roles.add(role.group(1));
            }
        }
        if (!roles.isEmpty()) {
            operation.addExtension(X_ROLES, roles);
        } else if (expression.contains("permitAll")) {
            operation.addExtension(X_ACCESS, "public");
        } else if (expression.contains("isAuthenticated")) {
            operation.addExtension(X_ACCESS, "signed-in");
        } else {
            operation.addExtension(X_EXPRESSION, expression);
        }
    }

    @Override
    public void customise(OpenAPI openApi) {
        Components components = openApi.getComponents() == null ? new Components() : openApi.getComponents();
        openApi.setComponents(components);
        components.addSchemas("ApiError", errorSchema());

        Map<String, String> described = new HashMap<>();
        for (ApiDocsTags.Entry entry : ApiDocsTags.all()) {
            described.put(entry.name(), entry.description());
        }
        Map<String, Tag> used = new TreeMap<>();
        java.util.Set<String> matched = new java.util.HashSet<>();
        if (openApi.getPaths() != null) {
            openApi.getPaths().forEach((path, item) -> item.readOperationsMap().forEach((method, operation) -> {
                String key = method.name() + " " + path;
                Map<String, String> hand = handWritten.get(key);
                if (hand != null) {
                    matched.add(key);
                    operation.setSummary(hand.get("summary"));
                    operation.setDescription(hand.get("description") == null ? null : hand.get("description").strip());
                }
                describe(path, method.name(), operation, hand != null);
                for (String tag : operation.getTags() == null ? List.<String>of() : operation.getTags()) {
                    used.computeIfAbsent(tag, name -> new Tag().name(name).description(described.get(name)));
                }
            }));
        }
        openApi.setTags(new ArrayList<>(used.values()));
        // Only meaningful when every group is documented; a filtered spec (a springdoc group) would warn wrongly.
        List<String> unused = handWritten.keySet().stream().filter(k -> !matched.contains(k)).sorted().toList();
        if (!unused.isEmpty()) {
            log.warn("API docs: {} hand-written entries in api-docs/operations.yml match no endpoint "
                    + "(renamed or removed?): {}", unused.size(), unused);
        }
    }

    @SuppressWarnings("unchecked")
    private static void describe(String path, String method, Operation operation, boolean handWritten) {
        Map<String, Object> ext = operation.getExtensions() == null ? Map.of() : operation.getExtensions();
        List<String> roles = (List<String>) ext.get(X_ROLES);
        boolean annotatedPublic = "public".equals(ext.get(X_ACCESS));
        boolean otherRule = ext.get(X_EXPRESSION) != null || "signed-in".equals(ext.get(X_ACCESS));
        boolean isPublic = roles == null && (annotatedPublic || (!otherRule && matchesPublic(path)));

        String access;
        if (roles != null) {
            access = "Roles: " + String.join(", ", roles.stream().map(r -> "`" + r + "`").toList());
        } else if (isPublic) {
            access = "Public, no sign-in needed";
        } else if (ext.get(X_EXPRESSION) != null) {
            access = "Access rule: `" + ext.get(X_EXPRESSION) + "`";
        } else {
            access = "Any signed-in user";
        }
        String accessLine = "**Access:** " + access
                + "  \n_The role check on the endpoint; the service may add tenant and ownership rules._";
        String existing = operation.getDescription() == null ? "" : operation.getDescription();
        // Hand-written text first, then who may call it; the automatic text keeps the access line on top.
        operation.setDescription(handWritten ? existing + "\n\n" + accessLine
                : existing.isEmpty() ? accessLine : accessLine + "\n\n" + existing);
        if (isPublic) {
            operation.setSecurity(List.of());
        }

        ApiResponses responses = operation.getResponses() == null ? new ApiResponses() : operation.getResponses();
        operation.setResponses(responses);
        boolean hasInput = operation.getRequestBody() != null
                || (operation.getParameters() != null && !operation.getParameters().isEmpty());
        boolean writes = !"GET".equals(method) && !"HEAD".equals(method);
        if (hasInput) {
            add(responses, "400", "Validation failed or the request body or a parameter is malformed.", true);
        }
        if (!isPublic) {
            add(responses, "401", "Missing, expired or invalid access token. No body.", false);
        }
        if (roles != null) {
            add(responses, "403", "Signed in, but the role or the tenant is not allowed to do this.", true);
        }
        if (path.contains("{")) {
            add(responses, "404", "The resource does not exist, or is not visible to the caller's tenant.", true);
        }
        if (writes) {
            add(responses, "409", "Conflict with the current state, for example a wrong status or a concurrent update.", true);
        }
        add(responses, "429", "Too many requests: the rate limit was exceeded.", true);
    }

    private static void add(ApiResponses responses, String code, String description, boolean withBody) {
        if (responses.containsKey(code)) {
            return;
        }
        ApiResponse response = new ApiResponse().description(description);
        if (withBody) {
            response.content(new Content().addMediaType("application/json",
                    new MediaType().schema(new Schema<>().$ref(ERROR_REF))));
        }
        responses.addApiResponse(code, response);
    }

    private static boolean matchesPublic(String path) {
        return PUBLIC_PATHS.stream().anyMatch(pattern -> MATCHER.match(pattern, path));
    }

    @SuppressWarnings({"rawtypes", "unchecked"})
    private static Schema<?> errorSchema() {
        Schema<Object> schema = new Schema<>();
        schema.setType("object");
        schema.setDescription("Envelope of every error response (same envelope as successful responses, with success=false).");
        Map<String, Schema> props = new java.util.LinkedHashMap<>();
        props.put("success", new Schema<>().type("boolean").example(false));
        props.put("data", new Schema<>().description("Extra data about the error, usually null."));
        props.put("message", new Schema<>().type("string").description("Technical message."));
        props.put("code", new Schema<>().type("string").description("Stable machine-readable error code, for client logic."));
        props.put("userMessage", new Schema<>().type("string").description("Text safe to show to the end user."));
        schema.setProperties(props);
        return schema;
    }

    /** "changeStatus_2" becomes "Change status". */
    static String humanize(String name) {
        String base = name.replaceAll("_\\d+$", "").replaceAll("([a-z0-9])([A-Z])", "$1 $2").toLowerCase();
        return base.isEmpty() ? name : Character.toUpperCase(base.charAt(0)) + base.substring(1);
    }
}
