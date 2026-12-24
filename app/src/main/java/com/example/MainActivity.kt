package com.example

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.PhotoLibrary
import androidx.compose.material.icons.filled.VideoLibrary
import androidx.compose.material.icons.outlined.AutoAwesome
import androidx.compose.material.icons.outlined.PhotoLibrary
import androidx.compose.material.icons.outlined.VideoLibrary
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import androidx.navigation.navArgument
import com.example.firebase.configureAppCheck
import com.example.ui.screens.CreateStudioScreen
import com.example.ui.screens.PhotosVaultScreen
import com.example.ui.screens.ProjectsLibraryScreen
import com.example.ui.screens.VideoPreviewScreen
import com.example.ui.theme.ScriptReelTheme
import com.example.ui.viewmodel.StudioViewModel

private const val ROUTE_CREATE = "create"
private const val ROUTE_PHOTOS = "photos"
private const val ROUTE_PROJECTS = "projects"
private const val ROUTE_PREVIEW = "preview/{projectId}"

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        // Configure App Check with launch intent before Compose UI or Firebase operations
        configureAppCheck(this, intent)

        enableEdgeToEdge()
        setContent {
            ScriptReelTheme {
                Surface(
                    modifier = Modifier.fillMaxSize(),
                    color = MaterialTheme.colorScheme.background,
                ) {
                    ScriptReelApp()
                }
            }
        }
    }
}

@Composable
private fun ScriptReelApp() {
    val navController = rememberNavController()
    val studioViewModel: StudioViewModel = viewModel()
    val backStackEntry by navController.currentBackStackEntryAsState()
    val currentRoute = backStackEntry?.destination?.route
    val showTopLevelNav = currentRoute == ROUTE_CREATE || currentRoute == ROUTE_PHOTOS || currentRoute == ROUTE_PROJECTS

    BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
        val useRail = maxWidth >= 640.dp

        Scaffold(
            contentWindowInsets = WindowInsets.safeDrawing,
            bottomBar = {
                if (showTopLevelNav && !useRail) {
                    NavigationBar(
                        containerColor = MaterialTheme.colorScheme.surface,
                    ) {
                        NavigationBarItem(
                            selected = currentRoute == ROUTE_CREATE,
                            onClick = {
                                navController.navigate(ROUTE_CREATE) {
                                    launchSingleTop = true
                                    popUpTo(ROUTE_CREATE) { inclusive = false }
                                }
                            },
                            icon = {
                                Icon(
                                    imageVector = if (currentRoute == ROUTE_CREATE) {
                                        Icons.Filled.AutoAwesome
                                    } else {
                                        Icons.Outlined.AutoAwesome
                                    },
                                    contentDescription = stringResource(R.string.nav_create),
                                )
                            },
                            label = { Text(stringResource(R.string.nav_create)) },
                            modifier = Modifier.testTag("nav_create_tab"),
                        )
                        NavigationBarItem(
                            selected = currentRoute == ROUTE_PHOTOS,
                            onClick = {
                                navController.navigate(ROUTE_PHOTOS) {
                                    launchSingleTop = true
                                    popUpTo(ROUTE_CREATE) { inclusive = false }
                                }
                            },
                            icon = {
                                Icon(
                                    imageVector = if (currentRoute == ROUTE_PHOTOS) {
                                        Icons.Filled.PhotoLibrary
                                    } else {
                                        Icons.Outlined.PhotoLibrary
                                    },
                                    contentDescription = stringResource(R.string.nav_photos),
                                )
                            },
                            label = { Text(stringResource(R.string.nav_photos)) },
                            modifier = Modifier.testTag("nav_photos_tab"),
                        )
                        NavigationBarItem(
                            selected = currentRoute == ROUTE_PROJECTS,
                            onClick = {
                                navController.navigate(ROUTE_PROJECTS) {
                                    launchSingleTop = true
                                    popUpTo(ROUTE_CREATE) { inclusive = false }
                                }
                            },
                            icon = {
                                Icon(
                                    imageVector = if (currentRoute == ROUTE_PROJECTS) {
                                        Icons.Filled.VideoLibrary
                                    } else {
                                        Icons.Outlined.VideoLibrary
                                    },
                                    contentDescription = stringResource(R.string.nav_projects),
                                )
                            },
                            label = { Text(stringResource(R.string.nav_projects)) },
                            modifier = Modifier.testTag("nav_projects_tab"),
                        )
                    }
                }
            },
        ) { innerPadding ->
            Row(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding),
            ) {
                if (showTopLevelNav && useRail) {
                    NavigationRail(
                        containerColor = MaterialTheme.colorScheme.surface,
                    ) {
                        NavigationRailItem(
                            selected = currentRoute == ROUTE_CREATE,
                            onClick = {
                                navController.navigate(ROUTE_CREATE) {
                                    launchSingleTop = true
                                }
                            },
                            icon = {
                                Icon(
                                    imageVector = if (currentRoute == ROUTE_CREATE) {
                                        Icons.Filled.AutoAwesome
                                    } else {
                                        Icons.Outlined.AutoAwesome
                                    },
                                    contentDescription = stringResource(R.string.nav_create),
                                )
                            },
                            label = { Text(stringResource(R.string.nav_create)) },
                        )
                        NavigationRailItem(
                            selected = currentRoute == ROUTE_PHOTOS,
                            onClick = {
                                navController.navigate(ROUTE_PHOTOS) {
                                    launchSingleTop = true
                                }
                            },
                            icon = {
                                Icon(
                                    imageVector = if (currentRoute == ROUTE_PHOTOS) {
                                        Icons.Filled.PhotoLibrary
                                    } else {
                                        Icons.Outlined.PhotoLibrary
                                    },
                                    contentDescription = stringResource(R.string.nav_photos),
                                )
                            },
                            label = { Text(stringResource(R.string.nav_photos)) },
                        )
                        NavigationRailItem(
                            selected = currentRoute == ROUTE_PROJECTS,
                            onClick = {
                                navController.navigate(ROUTE_PROJECTS) {
                                    launchSingleTop = true
                                }
                            },
                            icon = {
                                Icon(
                                    imageVector = if (currentRoute == ROUTE_PROJECTS) {
                                        Icons.Filled.VideoLibrary
                                    } else {
                                        Icons.Outlined.VideoLibrary
                                    },
                                    contentDescription = stringResource(R.string.nav_projects),
                                )
                            },
                            label = { Text(stringResource(R.string.nav_projects)) },
                        )
                    }
                }

                NavHost(
                    navController = navController,
                    startDestination = ROUTE_CREATE,
                    modifier = Modifier.weight(1f),
                ) {
                    composable(ROUTE_CREATE) {
                        CreateStudioScreen(
                            viewModel = studioViewModel,
                            onProjectReady = { projectId ->
                                navController.navigate("preview/$projectId")
                            },
                            onOpenPhotosVault = {
                                navController.navigate(ROUTE_PHOTOS) {
                                    launchSingleTop = true
                                    popUpTo(ROUTE_CREATE) { inclusive = false }
                                }
                            },
                        )
                    }
                    composable(ROUTE_PHOTOS) {
                        PhotosVaultScreen(
                            viewModel = studioViewModel,
                            onUseInCreate = {
                                navController.navigate(ROUTE_CREATE) {
                                    launchSingleTop = true
                                    popUpTo(ROUTE_CREATE) { inclusive = false }
                                }
                            },
                        )
                    }
                    composable(ROUTE_PROJECTS) {
                        ProjectsLibraryScreen(
                            viewModel = studioViewModel,
                            onOpenProject = { projectId ->
                                navController.navigate("preview/$projectId")
                            },
                            onCreateNew = {
                                navController.navigate(ROUTE_CREATE) {
                                    launchSingleTop = true
                                }
                            },
                        )
                    }
                    composable(
                        route = ROUTE_PREVIEW,
                        arguments = listOf(navArgument("projectId") { type = NavType.StringType }),
                    ) { entry ->
                        val projectId = entry.arguments?.getString("projectId").orEmpty()
                        VideoPreviewScreen(
                            projectId = projectId,
                            viewModel = studioViewModel,
                            onBack = { navController.popBackStack() },
                        )
                    }
                }
            }
        }
    }
}
