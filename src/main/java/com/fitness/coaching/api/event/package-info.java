/**
 * What {@code coaching} announces. It publishes and forgets: who reacts, and how, is none of its
 * business (docs/21 §21.3, §21.4). This is what keeps a level-3 module from depending on level 4
 * and above.
 */
@NamedInterface("events")
@NullMarked
package com.fitness.coaching.api.event;

import org.jspecify.annotations.NullMarked;
import org.springframework.modulith.NamedInterface;
