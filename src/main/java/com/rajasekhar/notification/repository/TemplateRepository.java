package com.rajasekhar.notification.repository;

import com.rajasekhar.notification.model.NotificationChannel;
import com.rajasekhar.notification.model.Template;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

/**
 * Repository for Template entity operations.
 * 
 * @author Rajasekhar Reddy Vaka
 */
@Repository
public interface TemplateRepository extends JpaRepository<Template, UUID> {

    /**
     * Find active template by name.
     */
    Optional<Template> findByNameAndActiveTrue(String name);

    /**
     * Find all templates for a channel.
     */
    List<Template> findByChannelAndActiveTrue(NotificationChannel channel);

    /**
     * Find all active templates.
     */
    List<Template> findByActiveTrue();

    /**
     * Check if template exists by name.
     */
    boolean existsByName(String name);
}
