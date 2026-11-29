package com.campushangout.android.designsystem.component

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.campushangout.android.R
import com.campushangout.android.designsystem.theme.CauBlue
import com.campushangout.android.designsystem.theme.LightBlue
import com.campushangout.android.designsystem.theme.Gray700
import com.campushangout.android.designsystem.theme.Ink

/** Sign-up progress (Figma): Account, Profile, Verify, Approval. [current] is 0-based. */
@Composable
fun ChSignupStepper(current: Int, modifier: Modifier = Modifier) {
    val labels = listOf(
        stringResource(R.string.step_account),
        stringResource(R.string.step_profile),
        stringResource(R.string.step_verify),
        stringResource(R.string.step_approval),
    )
    val description = stringResource(R.string.signup_step, current + 1, labels.size)
    Row(
        modifier = modifier.fillMaxWidth().semantics { contentDescription = description },
        horizontalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        labels.forEachIndexed { index, label ->
            Column(modifier = Modifier.weight(1f), horizontalAlignment = Alignment.CenterHorizontally) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(6.dp)
                        .clip(CircleShape)
                        .background(if (index <= current) CauBlue else LightBlue),
                )
                Text(
                    text = label,
                    style = MaterialTheme.typography.labelSmall,
                    fontWeight = if (index == current) FontWeight.SemiBold else FontWeight.Normal,
                    color = if (index == current) Ink else Gray700,
                )
            }
        }
    }
}
