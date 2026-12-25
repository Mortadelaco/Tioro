package com.example.tioro

import io.github.mortadelaco.tioro.R
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.ArrowBack
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.scale
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.navigation.NavController

import androidx.compose.ui.res.stringResource

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun NewProjectScreen(
    navController: NavController,
    viewModel: InquiViewModel,
    createNew: Boolean
) {
    val uiState by viewModel.uiState.collectAsState()
    
    // Si createNew es false y hay objetivos, los cargamos. Si createNew es true, forzamos lista vacía para edición limpia.
    val objectives = if (createNew) emptyList() else uiState.currentWeekObjectives
    val isLocked = if (createNew) false else uiState.isBlockLockedForWeek

    // Solo podemos editar el título si estamos creando el bloque
    var blockTitle by remember { 
        mutableStateOf(if (createNew) "" else objectives.firstOrNull()?.blockTitle ?: "") 
    }
    
    // Lista temporal para modo creación
    val draftObjectives = remember { mutableStateListOf<String>() }
    
    var newObjectiveText by remember { mutableStateOf("") }
    val context = androidx.compose.ui.platform.LocalContext.current

    Scaffold(
        containerColor = InquiDarkBackground,
        topBar = {
            TopAppBar(
                title = { 
                    Text(
                        text = stringResource(R.string.work_block_screen_title),
                        color = Color.White,
                        fontSize = 16.sp,
                        fontWeight = FontWeight.Bold
                    ) 
                },
                navigationIcon = {
                    IconButton(onClick = { navController.popBackStack() }) {
                        Icon(
                            imageVector = Icons.Default.ArrowBack,
                            contentDescription = stringResource(R.string.back),
                            tint = Color.White
                        )
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = InquiDarkBackground
                )
            )
        }
    ) { paddingValues ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(paddingValues)
                .padding(24.dp),
            verticalArrangement = Arrangement.SpaceBetween
        ) {
            Column(verticalArrangement = Arrangement.spacedBy(24.dp), modifier = Modifier.weight(1f)) {
                
                if (isLocked) {
                    Card(
                        shape = RoundedCornerShape(16.dp),
                        colors = CardDefaults.cardColors(containerColor = InquiSurface),
                        border = androidx.compose.foundation.BorderStroke(1.dp, InquiGold)
                    ) {
                        Text(
                            text = stringResource(R.string.work_block_locked_banner),
                            color = InquiGold,
                            modifier = Modifier.padding(16.dp),
                            fontSize = 14.sp
                        )
                    }
                }

                // Campo Nombre del Bloque
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        text = stringResource(R.string.label_block_title),
                        color = InquiTextMuted,
                        fontSize = 10.sp,
                        fontWeight = FontWeight.Bold,
                        letterSpacing = 1.sp
                    )
                    OutlinedTextField(
                        value = blockTitle,
                        onValueChange = { if (objectives.isEmpty()) blockTitle = it },
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(12.dp),
                        enabled = objectives.isEmpty(),
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedContainerColor = InquiSurface,
                            unfocusedContainerColor = InquiSurface,
                            focusedBorderColor = InquiGold,
                            unfocusedBorderColor = Color.Transparent,
                            focusedTextColor = Color.White,
                            unfocusedTextColor = Color.White,
                            disabledContainerColor = InquiSurface,
                            disabledTextColor = Color.White,
                            disabledBorderColor = Color.Transparent
                        ),
                        singleLine = true,
                        placeholder = { Text(stringResource(R.string.placeholder_block_title), color = InquiTextMuted) }
                    )
                }

                // Lista de objetivos
                Column(verticalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.weight(1f)) {
                    Text(
                        text = stringResource(R.string.label_objectives),
                        color = InquiTextMuted,
                        fontSize = 10.sp,
                        fontWeight = FontWeight.Bold,
                        letterSpacing = 1.sp
                    )
                    
                    val haptic = androidx.compose.ui.platform.LocalHapticFeedback.current
                    LazyColumn(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        if (createNew) {
                            items(draftObjectives) { draftObj ->
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .background(InquiSurface, RoundedCornerShape(12.dp))
                                        .padding(12.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.SpaceBetween
                                ) {
                                    Text(
                                        text = draftObj,
                                        color = Color.White,
                                        fontSize = 14.sp,
                                        modifier = Modifier.weight(1f).padding(start = 12.dp)
                                    )
                                    IconButton(onClick = { draftObjectives.remove(draftObj) }) {
                                        Icon(Icons.Default.Delete, contentDescription = stringResource(R.string.delete), tint = InquiTextMuted)
                                    }
                                }
                            }
                        } else {
                            items(objectives) { obj ->
                                val scale by androidx.compose.animation.core.animateFloatAsState(
                                    targetValue = if (obj.isCompleted) 1.2f else 1f,
                                    animationSpec = androidx.compose.animation.core.spring(
                                        dampingRatio = androidx.compose.animation.core.Spring.DampingRatioMediumBouncy,
                                        stiffness = androidx.compose.animation.core.Spring.StiffnessLow
                                    )
                                )
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .background(InquiSurface, RoundedCornerShape(12.dp))
                                        .padding(12.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.SpaceBetween
                                ) {
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        modifier = Modifier.weight(1f)
                                    ) {
                                        Checkbox(
                                            checked = obj.isCompleted,
                                            onCheckedChange = { 
                                                if (!isLocked) {
                                                    haptic.performHapticFeedback(androidx.compose.ui.hapticfeedback.HapticFeedbackType.LongPress)
                                                    viewModel.toggleWorkBlockObjectiveCompletion(obj)
                                                }
                                            },
                                            enabled = !isLocked,
                                            colors = CheckboxDefaults.colors(
                                                checkedColor = InquiGold,
                                                uncheckedColor = InquiTextMuted,
                                                checkmarkColor = InquiDarkBackground
                                            ),
                                            modifier = Modifier.scale(scale)
                                        )
                                        Text(
                                            text = obj.objectiveName,
                                            color = Color.White,
                                            fontSize = 14.sp
                                        )
                                    }
                                    if (!isLocked && !obj.isCompleted) {
                                        IconButton(onClick = { viewModel.deleteWorkBlockObjective(obj) }) {
                                            Icon(Icons.Default.Delete, contentDescription = stringResource(R.string.delete), tint = InquiTextMuted)
                                        }
                                    }
                                }
                            }
                        }
                    }
                }

                if (!isLocked) {
                    // Campo Añadir Objetivo
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        OutlinedTextField(
                            value = newObjectiveText,
                            onValueChange = { newObjectiveText = it },
                            modifier = Modifier.weight(1f),
                            shape = RoundedCornerShape(12.dp),
                            colors = OutlinedTextFieldDefaults.colors(
                                focusedContainerColor = InquiSurface,
                                unfocusedContainerColor = InquiSurface,
                                focusedBorderColor = InquiGold,
                                unfocusedBorderColor = Color.Transparent,
                                focusedTextColor = Color.White,
                                unfocusedTextColor = Color.White
                            ),
                            singleLine = true,
                            placeholder = { Text(stringResource(R.string.placeholder_new_objective), color = InquiTextMuted) }
                        )
                        IconButton(
                            onClick = {
                                if (newObjectiveText.isNotBlank() && blockTitle.isNotBlank()) {
                                    if (createNew) {
                                        draftObjectives.add(newObjectiveText)
                                    } else {
                                        viewModel.addWorkBlockObjective(title = blockTitle, objectiveName = newObjectiveText, context = context)
                                    }
                                    newObjectiveText = ""
                                }
                            },
                            modifier = Modifier
                                .background(InquiGold, RoundedCornerShape(12.dp))
                        ) {
                            Icon(Icons.Default.Add, contentDescription = stringResource(R.string.confirm), tint = InquiDarkBackground)
                        }
                    }
                }
            }

            if (createNew) {
                Button(
                    onClick = {
                        if (blockTitle.isNotBlank() && draftObjectives.isNotEmpty()) {
                            viewModel.createMultipleWorkBlockObjectives(blockTitle, draftObjectives, context)
                            navController.navigate("home") {
                                popUpTo(0) { inclusive = true }
                            }
                        }
                    },
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(56.dp)
                        .padding(top = 16.dp),
                    enabled = blockTitle.isNotBlank() && draftObjectives.isNotEmpty(),
                    colors = ButtonDefaults.buttonColors(containerColor = InquiGold),
                    shape = RoundedCornerShape(16.dp)
                ) {
                    Text(
                        text = stringResource(R.string.save),
                        color = InquiDarkBackground,
                        fontWeight = FontWeight.Bold,
                        fontSize = 16.sp
                    )
                }
            }
        }
    }
}
