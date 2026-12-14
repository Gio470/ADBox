package dev.adbox.fina.ui.component.coui

import androidx.compose.material3.Icon
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import com.itos.coui.R as CouiR
import dev.adbox.toolkit.R

@Composable
fun ManagerNextIcon() {
    Icon(painterResource(R.drawable.manager_coui_next), contentDescription = null)
}

@Composable
internal fun CouiPopupIcon(modifier: Modifier = Modifier) {
    Icon(painterResource(CouiR.drawable.coui_pop_up_next), null, modifier)
}

@Composable
fun ManagerMoreIcon(contentDescription: String?) {
    Icon(painterResource(R.drawable.manager_coui_more), contentDescription)
}
