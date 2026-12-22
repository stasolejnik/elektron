package pl.zse.bydgoszcz.elektron.data.update

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import pl.zse.bydgoszcz.elektron.domain.repository.UpdateHttpException

/** GitHub zgłasza przekroczony limit kodem 403 albo 429 (docs.github.com: Rate limits for the REST API). */
class UpdateRateLimitTest {
    private fun limited(code: Int, remaining: String? = null, retryAfter: String? = null) =
        UpdateHttpException.of(code, remaining, retryAfter).rateLimited

    @Test fun forbiddenWithExhaustedLimitIsARateLimit() {
        assertTrue(limited(403, remaining = "0"))
        assertTrue(limited(403, remaining = "12", retryAfter = "60"))
        assertTrue(limited(429))
    }

    @Test fun otherErrorsAreNotARateLimit() {
        assertFalse("odmowa dostępu, np. filtr sieci", limited(403))
        assertFalse(limited(403, remaining = "41"))
        assertFalse(limited(404, remaining = "0"))
        assertFalse(limited(500))
        assertEquals("GitHub: HTTP 403", UpdateHttpException.of(403, "0", null).message)
    }
}
