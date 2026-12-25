package com.scriptpad.app

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.runtime.Composable
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.rememberNavController
import androidx.navigation.navArgument
import com.scriptpad.app.data.ScreenplayRepository
import com.scriptpad.app.ui.projects.ProjectsScreen
import com.scriptpad.app.ui.projects.ProjectsViewModel
import com.scriptpad.app.ui.theme.ScriptPadTheme
import com.scriptpad.app.ui.workspace.ScriptWorkspaceScreen
import com.scriptpad.app.ui.workspace.WorkspaceViewModel

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        val repository = (application as ScriptPadApplication).repository
        setContent {
            ScriptPadTheme {
                ScriptPadNavApp(repository = repository)
            }
        }
    }
}

@Composable
private fun ScriptPadNavApp(repository: ScreenplayRepository) {
    val navController = rememberNavController()

    NavHost(
        navController = navController,
        startDestination = "projects"
    ) {
        composable("projects") {
            val vm: ProjectsViewModel = viewModel(
                factory = ProjectsViewModel.Factory(repository)
            )
            ProjectsScreen(
                viewModel = vm,
                onOpenScreenplay = { id ->
                    navController.navigate("workspace/$id")
                }
            )
        }

        composable(
            route = "workspace/{screenplayId}",
            arguments = listOf(navArgument("screenplayId") { type = NavType.LongType })
        ) { backStackEntry ->
            val screenplayId = backStackEntry.arguments?.getLong("screenplayId") ?: return@composable
            val vm: WorkspaceViewModel = viewModel(
                key = "workspace_$screenplayId",
                factory = WorkspaceViewModel.Factory(screenplayId, repository)
            )
            ScriptWorkspaceScreen(
                viewModel = vm,
                onNavigateBack = { navController.popBackStack() }
            )
        }
    }
}
