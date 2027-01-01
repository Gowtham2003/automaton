package com.gowthamg.automaton.model


/** The first tile not in use, or null if there are none left. */
fun freeTileSlot(automations: List<Automation>): Int? =
    TILE_SLOTS.firstOrNull { slot -> automations.none { it.tileSlot == slot } }
