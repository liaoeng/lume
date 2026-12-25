package io.lume.framework.openapi;

import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.http.MediaType;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * Modern Scalar API Reference page replacing legacy Swagger UI (enabled in dev/local only).
 */
@RestController
@ConditionalOnProperty(prefix = "lume.openapi", name = "scalar-enabled", havingValue = "true")
public class ScalarDocsController {

    private static final String SCALAR_HTML = """
        <!doctype html>
        <html lang="zh-CN">
        <head>
          <meta charset="utf-8" />
          <meta name="viewport" content="width=device-width, initial-scale=1" />
          <title>Lume API Reference</title>
          <style>
            body { margin: 0; font-family: system-ui, -apple-system, sans-serif; }
          </style>
        </head>
        <body>
          <script
            id="api-reference"
            data-url="/v3/api-docs"
            data-configuration='{"theme":"saturn","layout":"modern","darkMode":false,"hideModels":false}'
          ></script>
          <script src="https://cdn.jsdelivr.net/npm/@scalar/api-reference"></script>
        </body>
        </html>
        """;

    @GetMapping(value = "/docs", produces = MediaType.TEXT_HTML_VALUE)
    public String docs() {
        return SCALAR_HTML;
    }
}
