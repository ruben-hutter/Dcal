package com.dcal.data.ical

import net.fortuna.ical4j.model.Component
import net.fortuna.ical4j.model.Parameter
import net.fortuna.ical4j.model.Property
import net.fortuna.ical4j.model.PropertyContainer

/**
 * Kotlin interop helpers for ical4j 4.x.
 *
 * ical4j's fluent builder methods and generic property types cause Kotlin
 * type-inference failures. These wrappers use the non-generic underlying API.
 */
object Ical4jExtensions {

    /** Add a property to a component (PropertyList is immutable → replace). */
    fun addProperty(component: Component, property: Property) {
        val updated = component.propertyList.add(property)
        (component as PropertyContainer).setPropertyList(updated)
    }

    /** Remove properties with [name] from the component. */
    fun removeProperty(component: Component, name: String) {
        val updated = component.propertyList.removeAll(name)
        (component as PropertyContainer).setPropertyList(updated)
    }

    // ─── Property access ───────────────────────────────────────────

    /** Get the first property with [name], typed as [T], or null. */
    @Suppress("UNCHECKED_CAST")
    fun <T : Property> getProperty(component: Component, name: String): T? =
        component.propertyList.getAll()
            .firstOrNull { it.name.equals(name, ignoreCase = true) } as? T

    /** Get the first property with [name], typed as [T], or throw. */
    fun <T : Property> getRequiredProperty(component: Component, name: String): T =
        getProperty<T>(component, name)
            ?: throw NoSuchElementException("Required property '$name'")

    /**
     * Get the raw value (String) of the first property named [name], or null.
     * Use this when the property type is generic (RRule, DtStart, etc.) to
     * avoid Kotlin type-inference issues.
     */
    fun propValue(component: Component, name: String): String? =
        component.propertyList.getAll()
            .firstOrNull { it.name.equals(name, ignoreCase = true) }
            ?.value

    /** Check if a property with [name] exists. */
    fun hasProperty(component: Component, name: String): Boolean =
        component.propertyList.getAll().any { it.name.equals(name, ignoreCase = true) }

    // ─── Parameter access ──────────────────────────────────────────

    /** Get the value of a parameter named [paramName] on [property], or null. */
    fun paramValue(property: Property, paramName: String): String? {
        for (param in property.parameterList.getAll()) {
            if (param.name.equals(paramName, ignoreCase = true)) return param.value
        }
        return null
    }
}
