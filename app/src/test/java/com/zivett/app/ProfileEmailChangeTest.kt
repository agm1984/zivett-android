package com.zivett.app

import com.zivett.app.core.models.CustomerProfile
import com.zivett.app.core.network.ApiError
import com.zivett.app.core.network.JsonCoding
import com.zivett.app.core.network.PreviewApiClient
import com.zivett.app.core.network.ValidationErrors
import com.zivett.app.core.auth.AuthSession
import com.zivett.app.core.storage.InMemoryTokenStore
import com.zivett.app.features.customer.account.ProfileModel
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/// A new email needs the current password (docs/mobile-api.md "Changing
/// the email"): the field shows, and the body carries it, only then.
class ProfileEmailChangeTest {
    private val profile = CustomerProfile(CustomerProfile.Profile("Amara", "Okafor", "Amara Okafor", "amara@example.com"))

    private suspend fun loaded(client: PreviewApiClient = PreviewApiClient(mapOf("api/customer/profile" to profile))) =
        ProfileModel(client).apply { load() }

    @Test fun theSameEmailInAnotherCaseIsNotAChange() = runTest {
        val model = loaded()
        model.email = "  AMARA@example.com "
        assertFalse(model.emailChanged)

        model.email = "amara@new.example.com"
        assertTrue(model.emailChanged)
    }

    @Test fun thePasswordRidesOnlyWithANewEmail() = runTest {
        val model = loaded()
        model.currentPassword = "secret"
        model.phone = "5550123456"
        assertNull(model.body().currentPassword)
        assertFalse(JsonCoding.json.encodeToString(com.zivett.app.core.models.UpdateProfileBody.serializer(), model.body()).contains("current_password"))

        model.email = "amara@new.example.com"
        assertEquals("secret", model.body().currentPassword)
        assertTrue(JsonCoding.json.encodeToString(com.zivett.app.core.models.UpdateProfileBody.serializer(), model.body()).contains("\"current_password\":\"secret\""))
    }

    @Test fun aWrongPasswordShowsOnTheField() = runTest {
        val client = PreviewApiClient(mapOf("api/customer/profile" to profile))
        val model = loaded(client)
        model.email = "amara@new.example.com"
        client.errors["api/customer/profile"] = ApiError.Validation(ValidationErrors("That password is not right.", mapOf("current_password" to listOf("That password is not right."))))

        model.save(AuthSession(client, InMemoryTokenStore(), "Pixel"))

        assertEquals("That password is not right.", model.fieldErrors["current_password"])
    }
}
