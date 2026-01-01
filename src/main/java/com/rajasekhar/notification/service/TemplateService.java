package com.rajasekhar.notification.service;

import com.github.jknack.handlebars.Handlebars;
import com.github.jknack.handlebars.Template;
import com.rajasekhar.notification.exception.NotificationException;
import com.rajasekhar.notification.repository.TemplateRepository;
import lombok.extern.slf4j.Slf4j;
import org.springframework.cache.annotation.Cacheable;
import org.springframework.stereotype.Service;

import java.io.IOException;
import java.util.Map;
import java.util.Optional;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Template service for managing and rendering notification templates.
 * 
 * Uses Handlebars for dynamic template rendering with variable substitution.
 * Templates are cached for performance.
 * 
 * @author Rajasekhar Reddy Vaka
 */
@Service
@Slf4j
public class TemplateService {

    private final TemplateRepository templateRepository;
    private final Handlebars handlebars;
    private final ConcurrentHashMap<String, Template> templateCache;

    public TemplateService(TemplateRepository templateRepository) {
        this.templateRepository = templateRepository;
        this.handlebars = new Handlebars();
        this.templateCache = new ConcurrentHashMap<>();
        
        // Register custom helpers
        registerHelpers();
    }

    /**
     * Get template by name.
     * 
     * @param templateName Template name
     * @return Optional template
     */
    @Cacheable(value = "templates", key = "#templateName")
    public Optional<com.rajasekhar.notification.model.Template> getTemplate(String templateName) {
        return templateRepository.findByNameAndActiveTrue(templateName);
    }

    /**
     * Render a template string with provided data.
     * 
     * @param templateString Template string with Handlebars syntax
     * @param data Data for variable substitution
     * @return Rendered string
     */
    public String renderTemplate(String templateString, Map<String, Object> data) {
        try {
            // Check cache first
            Template template = templateCache.computeIfAbsent(
                    templateString,
                    this::compileTemplate
            );
            
            return template.apply(data != null ? data : Map.of());
        } catch (IOException e) {
            log.error("Failed to render template: {}", e.getMessage());
            throw new NotificationException("Template rendering failed", e);
        }
    }

    /**
     * Validate a template string.
     * 
     * @param templateString Template to validate
     * @return true if valid
     */
    public boolean validateTemplate(String templateString) {
        try {
            handlebars.compileInline(templateString);
            return true;
        } catch (IOException e) {
            log.warn("Invalid template: {}", e.getMessage());
            return false;
        }
    }

    /**
     * Preview a template with sample data.
     * 
     * @param templateName Template name
     * @param sampleData Sample data for preview
     * @return Rendered preview
     */
    public String previewTemplate(String templateName, Map<String, Object> sampleData) {
        com.rajasekhar.notification.model.Template template = getTemplate(templateName)
                .orElseThrow(() -> new NotificationException(
                        "Template not found: " + templateName));
        
        return renderTemplate(template.getBody(), sampleData);
    }

    /**
     * Clear template cache.
     */
    public void clearCache() {
        templateCache.clear();
        log.info("Template cache cleared");
    }

    /**
     * Compile a template string.
     */
    private Template compileTemplate(String templateString) {
        try {
            return handlebars.compileInline(templateString);
        } catch (IOException e) {
            throw new NotificationException("Failed to compile template", e);
        }
    }

    /**
     * Register custom Handlebars helpers.
     */
    private void registerHelpers() {
        // Date formatting helper
        handlebars.registerHelper("formatDate", (context, options) -> {
            if (context == null) return "";
            // Simple date formatting - in production use proper date library
            return context.toString();
        });

        // Currency formatting helper
        handlebars.registerHelper("formatCurrency", (context, options) -> {
            if (context == null) return "$0.00";
            try {
                double amount = Double.parseDouble(context.toString());
                return String.format("$%.2f", amount);
            } catch (NumberFormatException e) {
                return context.toString();
            }
        });

        // Uppercase helper
        handlebars.registerHelper("uppercase", (context, options) -> {
            if (context == null) return "";
            return context.toString().toUpperCase();
        });

        // Lowercase helper
        handlebars.registerHelper("lowercase", (context, options) -> {
            if (context == null) return "";
            return context.toString().toLowerCase();
        });

        // Truncate helper
        handlebars.registerHelper("truncate", (context, options) -> {
            if (context == null) return "";
            String text = context.toString();
            int length = options.hash("length", 50);
            if (text.length() <= length) return text;
            return text.substring(0, length) + "...";
        });
    }
}
