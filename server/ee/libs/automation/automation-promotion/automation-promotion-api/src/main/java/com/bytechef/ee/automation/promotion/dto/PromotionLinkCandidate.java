/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.automation.promotion.dto;

/**
 * A resource in the target environment that is not linked to the source being promoted but can be linked to it, so the
 * promotion updates it instead of creating a new one.
 *
 * @version ee
 *
 * @author Ivica Cardic
 */
public record PromotionLinkCandidate(long targetId, String name) {
}
