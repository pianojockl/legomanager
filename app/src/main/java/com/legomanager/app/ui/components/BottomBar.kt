package com.legomanager.app.ui.components

import androidx.compose.foundation.layout.Box
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Apps
import androidx.compose.material.icons.filled.Extension
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.Badge
import androidx.compose.material3.BadgedBox
import androidx.compose.material3.Icon
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.res.stringResource
import com.legomanager.app.R

enum class MainTab { SETS, BROWSE, MISSING }

@Composable
fun LegoBottomBar(
    selected: MainTab,
    missingCount: Int,
    onSelect: (MainTab) -> Unit,
) {
    NavigationBar {
        NavigationBarItem(
            selected = selected == MainTab.SETS,
            onClick = { onSelect(MainTab.SETS) },
            icon = {
                Icon(
                    imageVector = Icons.Filled.Extension,
                    contentDescription = null,
                )
            },
            label = { Text(stringResource(R.string.tab_sets)) },
        )
        NavigationBarItem(
            selected = selected == MainTab.BROWSE,
            onClick = { onSelect(MainTab.BROWSE) },
            icon = {
                Icon(
                    imageVector = Icons.Filled.Apps,
                    contentDescription = null,
                )
            },
            label = { Text(stringResource(R.string.tab_browse)) },
        )
        NavigationBarItem(
            selected = selected == MainTab.MISSING,
            onClick = { onSelect(MainTab.MISSING) },
            icon = {
                BadgedBox(
                    badge = {
                        if (missingCount > 0) {
                            Badge {
                                Text(if (missingCount > 99) "99+" else missingCount.toString())
                            }
                        }
                    },
                ) {
                    Icon(
                        imageVector = Icons.Filled.Warning,
                        contentDescription = null,
                    )
                }
            },
            label = { Text(stringResource(R.string.tab_missing)) },
        )
    }
}
