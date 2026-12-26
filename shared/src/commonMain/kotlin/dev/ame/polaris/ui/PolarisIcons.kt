package dev.ame.polaris.ui

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.addPathNodes
import androidx.compose.ui.unit.dp

/**
 * The app's icons: Material Symbols (Outlined), from
 * https://github.com/google/material-design-icons (Apache License 2.0).
 *
 * Each one is the SVG's path data turned into an ImageVector, so there's no big icon
 * library to download. To add an icon: find it on fonts.google.com/icons, open
 * symbols/web/<name>/materialsymbolsoutlined/<name>_24px.svg in that repo, and copy the
 * `d="..."` text into a new line below.
 *
 * Use with Icon(PolarisIcons.Home, contentDescription = "Home"). Icon() tints them,
 * so the colour here doesn't matter.
 */
object PolarisIcons {
    val Home: ImageVector by lazy { symbol("Home", "M240-200h120v-240h240v240h120v-360L480-740 240-560v360Zm-80 80v-480l320-240 320 240v480H520v-240h-80v240H160Zm320-350Z") }
    val Calendar: ImageVector by lazy { symbol("Calendar", "M200-80q-33 0-56.5-23.5T120-160v-560q0-33 23.5-56.5T200-800h40v-80h80v80h320v-80h80v80h40q33 0 56.5 23.5T840-720v560q0 33-23.5 56.5T760-80H200Zm0-80h560v-400H200v400Zm0-480h560v-80H200v80Zm0 0v-80 80Zm280 240q-17 0-28.5-11.5T440-440q0-17 11.5-28.5T480-480q17 0 28.5 11.5T520-440q0 17-11.5 28.5T480-400Zm-160 0q-17 0-28.5-11.5T280-440q0-17 11.5-28.5T320-480q17 0 28.5 11.5T360-440q0 17-11.5 28.5T320-400Zm320 0q-17 0-28.5-11.5T600-440q0-17 11.5-28.5T640-480q17 0 28.5 11.5T680-440q0 17-11.5 28.5T640-400ZM480-240q-17 0-28.5-11.5T440-280q0-17 11.5-28.5T480-320q17 0 28.5 11.5T520-280q0 17-11.5 28.5T480-240Zm-160 0q-17 0-28.5-11.5T280-280q0-17 11.5-28.5T320-320q17 0 28.5 11.5T360-280q0 17-11.5 28.5T320-240Zm320 0q-17 0-28.5-11.5T600-280q0-17 11.5-28.5T640-320q17 0 28.5 11.5T680-280q0 17-11.5 28.5T640-240Z") }
    val Tasks: ImageVector by lazy { symbol("Tasks", "M480-80q-83 0-156-31.5T197-197q-54-54-85.5-127T80-480q0-83 31.5-156T197-763q54-54 127-85.5T480-880q65 0 123 19t107 53l-58 59q-38-24-81-37.5T480-800q-133 0-226.5 93.5T160-480q0 133 93.5 226.5T480-160q133 0 226.5-93.5T800-480q0-18-2-36t-6-35l65-65q11 32 17 66t6 70q0 83-31.5 156T763-197q-54 54-127 85.5T480-80Zm-56-216L254-466l56-56 114 114 400-401 56 56-456 457Z") }
    val Schedule: ImageVector by lazy { symbol("Schedule", "m612-292 56-56-148-148v-184h-80v216l172 172ZM480-80q-83 0-156-31.5T197-197q-54-54-85.5-127T80-480q0-83 31.5-156T197-763q54-54 127-85.5T480-880q83 0 156 31.5T763-763q54 54 85.5 127T880-480q0 83-31.5 156T763-197q-54 54-127 85.5T480-80Zm0-400Zm0 320q133 0 226.5-93.5T800-480q0-133-93.5-226.5T480-800q-133 0-226.5 93.5T160-480q0 133 93.5 226.5T480-160Z") }
    val Notes: ImageVector by lazy { symbol("Notes", "M200-200h360v-200h200v-360H200v560Zm0 80q-33 0-56.5-23.5T120-200v-560q0-33 23.5-56.5T200-840h560q33 0 56.5 23.5T840-760v400L600-120H200Zm80-280v-80h200v80H280Zm0-160v-80h400v80H280Zm-80 360v-560 560Z") }
    val Add: ImageVector by lazy { symbol("Add", "M440-440H200v-80h240v-240h80v240h240v80H520v240h-80v-240Z") }
    val Delete: ImageVector by lazy { symbol("Delete", "M280-120q-33 0-56.5-23.5T200-200v-520h-40v-80h200v-40h240v40h200v80h-40v520q0 33-23.5 56.5T680-120H280Zm400-600H280v520h400v-520ZM360-280h80v-360h-80v360Zm160 0h80v-360h-80v360ZM280-720v520-520Z") }
    val Search: ImageVector by lazy { symbol("Search", "M784-120 532-372q-30 24-69 38t-83 14q-109 0-184.5-75.5T120-580q0-109 75.5-184.5T380-840q109 0 184.5 75.5T640-580q0 44-14 83t-38 69l252 252-56 56ZM380-400q75 0 127.5-52.5T560-580q0-75-52.5-127.5T380-760q-75 0-127.5 52.5T200-580q0 75 52.5 127.5T380-400Z") }
    val ChevronLeft: ImageVector by lazy { symbol("ChevronLeft", "M560-240 320-480l240-240 56 56-184 184 184 184-56 56Z") }
    val ChevronRight: ImageVector by lazy { symbol("ChevronRight", "M504-480 320-664l56-56 240 240-240 240-56-56 184-184Z") }
    val Close: ImageVector by lazy { symbol("Close", "m256-200-56-56 224-224-224-224 56-56 224 224 224-224 56 56-224 224 224 224-56 56-224-224-224 224Z") }
    val Pin: ImageVector by lazy { symbol("Pin", "m640-480 80 80v80H520v240l-40 40-40-40v-240H240v-80l80-80v-280h-40v-80h400v80h-40v280Zm-286 80h252l-46-46v-314H400v314l-46 46Zm126 0Z") }
    val Edit: ImageVector by lazy { symbol("Edit", "M200-200h57l391-391-57-57-391 391v57Zm-80 80v-170l528-527q12-11 26.5-17t30.5-6q16 0 31 6t26 18l55 56q12 11 17.5 26t5.5 30q0 16-5.5 30.5T817-647L290-120H120Zm640-584-56-56 56 56Zm-141 85-28-29 57 57-29-28Z") }
    val Preview: ImageVector by lazy { symbol("Preview", "M480-320q75 0 127.5-52.5T660-500q0-75-52.5-127.5T480-680q-75 0-127.5 52.5T300-500q0 75 52.5 127.5T480-320Zm0-72q-45 0-76.5-31.5T372-500q0-45 31.5-76.5T480-608q45 0 76.5 31.5T588-500q0 45-31.5 76.5T480-392Zm0 192q-146 0-266-81.5T40-500q54-137 174-218.5T480-800q146 0 266 81.5T920-500q-54 137-174 218.5T480-200Zm0-300Zm0 220q113 0 207.5-59.5T832-500q-50-101-144.5-160.5T480-720q-113 0-207.5 59.5T128-500q50 101 144.5 160.5T480-280Z") }
    val Back: ImageVector by lazy { symbol("Back", "m313-440 224 224-57 56-320-320 320-320 57 56-224 224h487v80H313Z") }
    val Bell: ImageVector by lazy { symbol("Bell", "M160-200v-80h80v-280q0-83 50-147.5T420-792v-28q0-25 17.5-42.5T480-880q25 0 42.5 17.5T540-820v28q80 20 130 84.5T720-560v280h80v80H160Zm320-300Zm0 420q-33 0-56.5-23.5T400-160h160q0 33-23.5 56.5T480-80ZM320-280h320v-280q0-66-47-113t-113-47q-66 0-113 47t-47 113v280Z") }
    // These are drawn by hand in the same style
    val Folder: ImageVector by lazy { symbol("Folder", "M80-160v-640h320l80 80h400v560H80Zm80-80h640v-400H447l-80-80H160v480Z") }
    val NewFolder: ImageVector by lazy { symbol("NewFolder", "M80-160v-640h320l80 80h400v560H80Zm80-80h640v-400H447l-80-80H160v480ZM440-300v-100H340v-80h100v-100h80v100h100v80H520v100h-80Z") }
    val CheckBox: ImageVector by lazy { symbol("CheckBox", "M120-120v-720h720v720H120Zm80-80h560v-560H200v560Zm223-105L254-474l56-56 113 113 227-227 56 56-283 283Z") }
    val Bullets: ImageVector by lazy { symbol("Bullets", "M340-200v-80h500v80H340Zm0-240v-80h500v80H340Zm0-240v-80h500v80H340ZM130-190v-100h100v100H130Zm0-240v-100h100v100H130Zm0-240v-100h100v100H130Z") }
    val Table: ImageVector by lazy { symbol("Table", "M120-160v-640h720v640H120Zm80-80h240v-160H200v160Zm320 0h240v-160H520v160ZM200-480h240v-160H200v160Zm320 0h240v-160H520v160Z") }
    val Indent: ImageVector by lazy { symbol("Indent", "M120-120v-80h720v80H120Zm320-160v-80h400v80H440Zm0-160v-80h400v80H440Zm0-160v-80h400v80H440ZM120-760v-80h720v80H120Zm0 440v-320l160 160-160 160Z") }
    val Undo: ImageVector by lazy { symbol("Undo", "M280-200v-80h284q63 0 109.5-40T720-420q0-60-46.5-100T564-560H312l104 104-56 56-200-200 200-200 56 56-104 104h252q97 0 166.5 63T800-420q0 94-69.5 157T564-200H280Z") }
}

/** Material Symbols use a 960×960 grid whose y-axis runs from -960 to 0, hence the shift. */
private fun symbol(name: String, vararg paths: String): ImageVector =
    ImageVector.Builder(
        name = name,
        defaultWidth = 24.dp,
        defaultHeight = 24.dp,
        viewportWidth = 960f,
        viewportHeight = 960f,
    ).apply {
        addGroup(translationY = 960f)
        paths.forEach { addPath(pathData = addPathNodes(it), fill = SolidColor(Color.Black)) }
        clearGroup()
    }.build()
