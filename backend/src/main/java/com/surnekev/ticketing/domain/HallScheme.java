package com.surnekev.ticketing.domain;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

import java.time.Instant;

@Entity
@Table(name = "hall_schemes")
@Getter
@Setter
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class HallScheme {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(nullable = false)
    private String name;

    private String venue;

    private String city;

    @Column(name = "venue_id")
    private Long venueId;

    @Column(columnDefinition = "TEXT")
    private String description;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 32)
    private HallSchemeStatus status;

    /** Редактируемый исходник схемы. Для импортированного SVG заполняется на этапе редактора. */
    @Column(name = "source_json", columnDefinition = "TEXT")
    private String sourceJson;

    /** Очищенный SVG, который можно отдать карте зала. */
    @Column(name = "svg_content", columnDefinition = "TEXT")
    private String svgContent;

    /** Сводка столов, мест и результат проверки разметки. */
    @Column(name = "layout_json", columnDefinition = "TEXT")
    private String layoutJson;

    @Column(nullable = false)
    private int version;

    @Column(name = "source_type", nullable = false, length = 32)
    private String sourceType;

    @Column(name = "created_by", length = 128)
    private String createdBy;

    @Column(name = "created_at", nullable = false)
    private Instant createdAt;

    @Column(name = "updated_at", nullable = false)
    private Instant updatedAt;
}
