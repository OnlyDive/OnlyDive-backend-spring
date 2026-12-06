package com.onlydive.onlydive.model;

/**
 * Recreational diving certifications. The first five follow the level names
 * used by PADI and SSI, the CMAS ones the Polish KDP/CMAS star system.
 * Stored by name (see User.licence), so the order can change safely.
 */
public enum LicenceEnum {
    OPEN_WATER_DIVER,
    ADVANCED_OPEN_WATER_DIVER,
    RESCUE_DIVER,
    DIVEMASTER,
    INSTRUCTOR,
    CMAS_ONE_STAR,
    CMAS_TWO_STAR,
    CMAS_THREE_STAR
}
