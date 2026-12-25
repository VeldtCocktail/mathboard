package com.example.mathboard.ui

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Checkbox
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import com.example.mathboard.R
import com.example.mathboard.canvas.Stroke
import com.example.mathboard.export.BoardImageRenderer
import com.example.mathboard.export.ExportFormat
import com.example.mathboard.export.ImageBackground
import com.example.mathboard.export.PdfExportPlanner
import com.example.mathboard.export.worldBounds
import com.example.mathboard.recognition.RecognitionLanguage

/** What the user picked in [ExportDialog]. [background] applies to PNG only,
 *  [includeGrid] to stroke-LaTeX only, [language] to text exports only. */
enum class ExportKind(val format: ExportFormat, val isText: Boolean) {
    Png(ExportFormat.Png, false),
    PdfText(ExportFormat.Pdf, true),
    TexText(ExportFormat.Tex, true),
    PdfStrokes(ExportFormat.Pdf, false),
    TexStrokes(ExportFormat.Tex, false),
}

data class ExportChoice(
    val kind: ExportKind,
    val background: ImageBackground = ImageBackground.White,
    val includeGrid: Boolean = false,
    val language: RecognitionLanguage = RecognitionLanguage.French,
) {
    val format: ExportFormat get() = kind.format
}

/**
 * Export options: format (PNG image, PDF document, LaTeX source), the
 * options for that format, and the two ways to get the file out — save it
 * (gallery for PNG, Downloads for documents) or share it.
 *
 * Styling comes from the app theme tokens (ui/theme/Theme.kt) via
 * MaterialTheme, like every other dialog; every control is a labelled
 * radio/checkbox row with proper semantics.
 */
@Composable
fun ExportDialog(
    strokes: List<Stroke>,
    onSave: (ExportChoice) -> Unit,
    onShare: (ExportChoice) -> Unit,
    onDismiss: () -> Unit,
) {
    var kind by remember { mutableStateOf(ExportKind.PdfText) }
    var language by remember { mutableStateOf(RecognitionLanguage.French) }
    var background by remember { mutableStateOf(ImageBackground.White) }
    var includeGrid by remember { mutableStateOf(false) }
    val choice = ExportChoice(kind, background, includeGrid, language)

    val imagePlan = remember(strokes) { BoardImageRenderer.plan(strokes) }
    val pdfPlan = remember(strokes) {
        strokes.worldBounds()?.let { PdfExportPlanner.planForBounds(it) }
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.export_title)) },
        text = {
            Column(modifier = Modifier.verticalScroll(rememberScrollState())) {
                SectionLabel(stringResource(R.string.export_format))
                Column(modifier = Modifier.selectableGroup()) {
                    OptionRow(kind == ExportKind.PdfText,
                        stringResource(R.string.export_format_pdf_text)) { kind = ExportKind.PdfText }
                    OptionRow(kind == ExportKind.TexText,
                        stringResource(R.string.export_format_tex_text)) { kind = ExportKind.TexText }
                    OptionRow(kind == ExportKind.Png,
                        stringResource(R.string.export_format_png)) { kind = ExportKind.Png }
                    OptionRow(kind == ExportKind.PdfStrokes,
                        stringResource(R.string.export_format_pdf)) { kind = ExportKind.PdfStrokes }
                    OptionRow(kind == ExportKind.TexStrokes,
                        stringResource(R.string.export_format_tex)) { kind = ExportKind.TexStrokes }
                }

                when (kind) {
                    ExportKind.PdfText, ExportKind.TexText -> {
                        InfoText(stringResource(R.string.export_text_info))
                        SectionLabel(stringResource(R.string.export_language))
                        Column(modifier = Modifier.selectableGroup()) {
                            OptionRow(language == RecognitionLanguage.French,
                                stringResource(R.string.export_language_fr)) {
                                language = RecognitionLanguage.French
                            }
                            OptionRow(language == RecognitionLanguage.English,
                                stringResource(R.string.export_language_en)) {
                                language = RecognitionLanguage.English
                            }
                        }
                    }

                    ExportKind.Png -> {
                        if (imagePlan != null) {
                            InfoText(
                                stringResource(
                                    R.string.export_size,
                                    imagePlan.widthPx,
                                    imagePlan.heightPx,
                                ),
                            )
                        }
                        SectionLabel(stringResource(R.string.export_background))
                        Column(modifier = Modifier.selectableGroup()) {
                            OptionRow(
                                selected = background == ImageBackground.White,
                                label = stringResource(R.string.export_white),
                                onClick = { background = ImageBackground.White },
                            )
                            OptionRow(
                                selected = background == ImageBackground.Transparent,
                                label = stringResource(R.string.export_transparent),
                                onClick = { background = ImageBackground.Transparent },
                            )
                        }
                    }

                    ExportKind.PdfStrokes -> {
                        InfoText(
                            if (pdfPlan != null) {
                                pluralStringResource(
                                    R.plurals.export_pdf_pages,
                                    pdfPlan.pageCount,
                                    pdfPlan.pageCount,
                                )
                            } else {
                                stringResource(R.string.export_pdf_info)
                            },
                        )
                    }

                    ExportKind.TexStrokes -> {
                        InfoText(stringResource(R.string.export_tex_info))
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier
                                .fillMaxWidth()
                                .toggleable(
                                    value = includeGrid,
                                    role = Role.Checkbox,
                                    onValueChange = { includeGrid = it },
                                )
                                .padding(vertical = 8.dp),
                        ) {
                            // The row handles the click, so the checkbox itself
                            // needs no handler.
                            Checkbox(checked = includeGrid, onCheckedChange = null)
                            Text(
                                stringResource(R.string.export_tex_grid),
                                modifier = Modifier.padding(start = 12.dp),
                            )
                        }
                    }
                }
            }
        },
        confirmButton = {
            Row {
                TextButton(onClick = { onShare(choice) }) {
                    Text(stringResource(R.string.export_share))
                }
                TextButton(onClick = { onSave(choice) }) {
                    Text(
                        stringResource(
                            if (kind == ExportKind.Png) {
                                R.string.export_save
                            } else {
                                R.string.export_save_downloads
                            },
                        ),
                    )
                }
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text(stringResource(R.string.cancel)) }
        },
    )
}

@Composable
private fun SectionLabel(text: String) {
    Text(
        text = text,
        style = MaterialTheme.typography.labelMedium,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        modifier = Modifier.padding(top = 12.dp, bottom = 4.dp),
    )
}

@Composable
private fun InfoText(text: String) {
    Text(
        text = text,
        style = MaterialTheme.typography.bodyMedium,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        modifier = Modifier.padding(top = 12.dp, bottom = 4.dp),
    )
}

@Composable
private fun OptionRow(
    selected: Boolean,
    label: String,
    onClick: () -> Unit,
) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier
            .fillMaxWidth()
            .selectable(selected = selected, role = Role.RadioButton, onClick = onClick)
            .padding(vertical = 8.dp),
    ) {
        // The row handles the click, so the radio button itself needs no handler.
        RadioButton(selected = selected, onClick = null)
        Text(label, modifier = Modifier.padding(start = 12.dp))
    }
}
