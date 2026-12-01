package com.aeroops.resourcing;

import java.util.List;

/** {@code skippedTemplates} names templates whose work-area master has no matching active
 * instance configured yet — generation never invents an instance to fill the gap. */
public record GenerateRequirementsResult(List<Requirement> created, List<String> skippedTemplates) {
}
