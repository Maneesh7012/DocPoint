package com.example.ui.screens

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowForward
import androidx.compose.material.icons.rounded.AutoFixHigh
import androidx.compose.material.icons.rounded.Badge
import androidx.compose.material.icons.rounded.CallSplit
import androidx.compose.material.icons.rounded.Compress
import androidx.compose.material.icons.rounded.CreditCard
import androidx.compose.material.icons.rounded.Draw
import androidx.compose.material.icons.rounded.FormatListNumbered
import androidx.compose.material.icons.rounded.HideSource
import androidx.compose.material.icons.rounded.Image
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.LockOpen
import androidx.compose.material.icons.rounded.MergeType
import androidx.compose.material.icons.rounded.Pages
import androidx.compose.material.icons.rounded.PhotoCameraFront
import androidx.compose.material.icons.rounded.PictureAsPdf
import androidx.compose.material.icons.rounded.QrCodeScanner
import androidx.compose.material.icons.rounded.ReceiptLong
import androidx.compose.material.icons.rounded.Reorder
import androidx.compose.material.icons.rounded.RotateRight
import androidx.compose.material.icons.rounded.Security
import androidx.compose.material.icons.rounded.TextFields
import androidx.compose.material.icons.rounded.Transform
import androidx.compose.material.icons.rounded.WaterDrop
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import com.example.ui.components.springPressScale
import com.example.ui.theme.DocPointTheme
import com.example.ui.theme.ThemeMode

private data class ToolCardSpec(
    val id: String,
    val title: String,
    val subtitle: String,
    val icon: ImageVector,
    val accent: Color
)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ToolsScreen(
    onOpenExamResizer: () -> Unit,
    onOpenPdfToImage: () -> Unit,
    onOpenImageToText: () -> Unit,
    onOpenScannerWithMode: (String) -> Unit,
    onOpenPdfTool: (String) -> Unit,
    onOpenSignatureMaker: () -> Unit,
    onOpenQrScanner: () -> Unit,
    onOpenReceiptScanner: () -> Unit,
    onOpenPassportPhoto: () -> Unit,
    modifier: Modifier = Modifier
) {
    val convertTools = listOf(
        ToolCardSpec("image_to_pdf", "Image to PDF", "Combine photos into PDF", Icons.Rounded.PictureAsPdf, MaterialTheme.colorScheme.primary),
        ToolCardSpec("pdf_to_image", "PDF to Image", "Export pages at 72–300 DPI", Icons.Rounded.Image, MaterialTheme.colorScheme.secondary),
        ToolCardSpec("image_to_text", "Image to Text", "On-device OCR + CSV", Icons.Rounded.TextFields, MaterialTheme.colorScheme.tertiary),
        ToolCardSpec("convert_image", "Convert Image", "JPG, PNG, and WebP", Icons.Rounded.Transform, MaterialTheme.colorScheme.primary)
    )

    val pdfTools = listOf(
        ToolCardSpec("merge", "Merge PDF", "Combine multiple files", Icons.Rounded.MergeType, MaterialTheme.colorScheme.primary),
        ToolCardSpec("split", "Split PDF", "Separate into parts", Icons.Rounded.CallSplit, MaterialTheme.colorScheme.secondary),
        ToolCardSpec("compress", "Compress PDF", "Shrink to target KB", Icons.Rounded.Compress, MaterialTheme.colorScheme.tertiary),
        ToolCardSpec("rotate", "Rotate Pages", "Fix page orientation", Icons.Rounded.RotateRight, MaterialTheme.colorScheme.primary),
        ToolCardSpec("reorder", "Reorder Pages", "Arrange or delete pages", Icons.Rounded.Reorder, MaterialTheme.colorScheme.secondary),
        ToolCardSpec("extract", "Extract Pages", "Save picked page range", Icons.Rounded.Pages, MaterialTheme.colorScheme.primary),
        ToolCardSpec("protect", "Protect PDF", "Encrypt with password", Icons.Rounded.Lock, MaterialTheme.colorScheme.tertiary),
        ToolCardSpec("unlock", "Unlock PDF", "Remove known password", Icons.Rounded.LockOpen, MaterialTheme.colorScheme.secondary),
        ToolCardSpec("watermark", "Watermark", "Stamp text across pages", Icons.Rounded.WaterDrop, MaterialTheme.colorScheme.primary),
        ToolCardSpec("page_numbers", "Page Numbers", "Add footer numbering", Icons.Rounded.FormatListNumbered, MaterialTheme.colorScheme.secondary),
        ToolCardSpec("sign", "Sign PDF", "Place saved signature", Icons.Rounded.Draw, MaterialTheme.colorScheme.tertiary),
        ToolCardSpec("redact", "Redact", "Black out sensitive regions", Icons.Rounded.HideSource, MaterialTheme.colorScheme.error),
        ToolCardSpec("remove_metadata", "Strip Metadata", "Clean author & XMP tags", Icons.Rounded.Security, MaterialTheme.colorScheme.secondary)
    )

    val utilityTools = listOf(
        ToolCardSpec("id_card", "ID Card Scan", "Front + back on one A4", Icons.Rounded.CreditCard, MaterialTheme.colorScheme.primary),
        ToolCardSpec("passport_photo", "Passport Photo", "35×45 mm print sheets", Icons.Rounded.PhotoCameraFront, MaterialTheme.colorScheme.secondary),
        ToolCardSpec("receipt_scanner", "Receipt Scanner", "Totals & date to CSV", Icons.Rounded.ReceiptLong, MaterialTheme.colorScheme.tertiary),
        ToolCardSpec("qr_scanner", "QR & Barcode", "Instant offline decode", Icons.Rounded.QrCodeScanner, MaterialTheme.colorScheme.primary),
        ToolCardSpec("signature_maker", "Signature Maker", "Draw or scan crisp ink", Icons.Rounded.AutoFixHigh, MaterialTheme.colorScheme.secondary)
    )

    fun dispatchTool(id: String) {
        when (id) {
            "pdf_to_image" -> onOpenPdfToImage()
            "image_to_text" -> onOpenImageToText()
            "id_card" -> onOpenScannerWithMode("ID_CARD")
            "passport_photo" -> onOpenPassportPhoto()
            "receipt_scanner" -> onOpenReceiptScanner()
            "qr_scanner" -> onOpenQrScanner()
            "signature_maker" -> onOpenSignatureMaker()
            else -> onOpenPdfTool(id)
        }
    }

    Column(modifier = modifier.fillMaxSize()) {
        TopAppBar(
            title = {
                Text(
                    text = "Tools",
                    style = MaterialTheme.typography.headlineMedium,
                    fontWeight = FontWeight.Bold
                )
            }
        )

        LazyVerticalGrid(
            columns = GridCells.Adaptive(minSize = 160.dp),
            contentPadding = PaddingValues(16.dp),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
            modifier = Modifier.fillMaxSize()
        ) {
            // Featured Exam Photo & Signature Resizer card at the top
            item(span = { GridItemSpan(maxLineSpan) }) {
                Card(
                    onClick = onOpenExamResizer,
                    shape = RoundedCornerShape(24.dp),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.primaryContainer),
                    modifier = Modifier
                        .fillMaxWidth()
                        .springPressScale()
                        .testTag("featured_exam_resizer_card")
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(18.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Surface(
                            shape = RoundedCornerShape(18.dp),
                            color = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(56.dp)
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                Icon(
                                    imageVector = Icons.Rounded.Badge,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.onPrimary,
                                    modifier = Modifier.size(30.dp)
                                )
                            }
                        }
                        Spacer(Modifier.width(14.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Surface(
                                color = MaterialTheme.colorScheme.tertiary,
                                shape = CircleShape
                            ) {
                                Text(
                                    text = "FEATURED UTILITY",
                                    style = MaterialTheme.typography.labelSmall,
                                    fontWeight = FontWeight.Bold,
                                    color = MaterialTheme.colorScheme.onTertiary,
                                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp)
                                )
                            }
                            Spacer(Modifier.height(6.dp))
                            Text(
                                text = "Exam Photo & Signature Resizer",
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.onPrimaryContainer
                            )
                            Text(
                                text = "Kerala PSC, SSC, UPSC, IBPS, RRB, TNPSC, UPPSC, MPSC, BPSC & Custom",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.85f)
                            )
                        }
                        Icon(
                            imageVector = Icons.AutoMirrored.Rounded.ArrowForward,
                            contentDescription = "Open Exam Resizer",
                            tint = MaterialTheme.colorScheme.onPrimaryContainer
                        )
                    }
                }
            }

            item(span = { GridItemSpan(maxLineSpan) }) {
                SectionHeader("Convert")
            }
            items(convertTools, key = { it.id }) { tool ->
                ToolGridCard(tool = tool, onClick = { dispatchTool(tool.id) })
            }

            item(span = { GridItemSpan(maxLineSpan) }) {
                SectionHeader("PDF tools")
            }
            items(pdfTools, key = { it.id }) { tool ->
                ToolGridCard(tool = tool, onClick = { dispatchTool(tool.id) })
            }

            item(span = { GridItemSpan(maxLineSpan) }) {
                SectionHeader("Utilities")
            }
            items(utilityTools, key = { it.id }) { tool ->
                ToolGridCard(tool = tool, onClick = { dispatchTool(tool.id) })
            }
        }
    }
}

@Composable
private fun SectionHeader(title: String) {
    Text(
        text = title,
        style = MaterialTheme.typography.titleLarge,
        modifier = Modifier.padding(top = 6.dp, bottom = 2.dp)
    )
}

@Composable
private fun ToolGridCard(tool: ToolCardSpec, onClick: () -> Unit) {
    Card(
        shape = RoundedCornerShape(24.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        elevation = CardDefaults.cardElevation(defaultElevation = 1.dp),
        modifier = Modifier
            .fillMaxWidth()
            .springPressScale()
            .clip(RoundedCornerShape(24.dp))
            .clickable(onClick = onClick)
            .testTag("tool_${tool.id}")
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Surface(
                shape = RoundedCornerShape(14.dp),
                color = tool.accent.copy(alpha = 0.14f),
                modifier = Modifier.size(44.dp)
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Icon(
                        imageVector = tool.icon,
                        contentDescription = null,
                        tint = tool.accent,
                        modifier = Modifier.size(24.dp)
                    )
                }
            }
            Text(
                text = tool.title,
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.SemiBold
            )
            Text(
                text = tool.subtitle,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}

@Preview(showBackground = true)
@Composable
private fun ToolsLightPreview() {
    DocPointTheme(themeMode = ThemeMode.LIGHT) {
        ToolsScreen({}, {}, {}, {}, {}, {}, {}, {}, {})
    }
}

@Preview(showBackground = true)
@Composable
private fun ToolsDarkPreview() {
    DocPointTheme(themeMode = ThemeMode.DARK) {
        ToolsScreen({}, {}, {}, {}, {}, {}, {}, {}, {})
    }
}
