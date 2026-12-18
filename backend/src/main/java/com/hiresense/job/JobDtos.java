package com.hiresense.job;

import jakarta.validation.Valid;
import jakarta.validation.constraints.DecimalMax;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

import java.math.BigDecimal;
import java.util.List;

public final class JobDtos {
    private JobDtos() {}

    public record SkillInput(
            @NotBlank @Size(max = 80) String name,
            @DecimalMin("0.1") @DecimalMax("3.0") BigDecimal weight,
            Boolean required
    ) {}

    public record JobRequest(
            @NotBlank @Size(max = 160) String title,
            @NotBlank @Size(max = 160) String company,
            @NotBlank @Size(min = 40, max = 12000) String description,
            @Size(max = 4000) String responsibilities,
            @Size(max = 120) String location,
            Boolean remote,
            @Pattern(regexp = "FULL_TIME|PART_TIME|CONTRACT|INTERNSHIP") String employmentType,
            @Pattern(regexp = "INTERN|JUNIOR|MID|SENIOR|LEAD") String experienceLevel,
            @Min(0) @Max(10_000_000) Integer minSalary,
            @Min(0) @Max(10_000_000) Integer maxSalary,
            @Size(min = 3, max = 3) String currency,
            @NotEmpty @Size(max = 25) List<@Valid SkillInput> skills
    ) {}
}
