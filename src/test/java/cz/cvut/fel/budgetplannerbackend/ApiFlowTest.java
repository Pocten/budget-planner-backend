package cz.cvut.fel.budgetplannerbackend;

import com.jayway.jsonpath.JsonPath;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.ActiveProfiles;

import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.util.Base64;

import static org.junit.jupiter.api.Assertions.assertAll;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** The application over real HTTP: what an owner can do with a wallet, and what a stranger must not. */
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
@ActiveProfiles("test")
class ApiFlowTest {

    private final HttpClient http = HttpClient.newHttpClient();

    @Value("${local.server.port}")
    private int port;

    @Test
    void ownerWorksWithTheWallet() throws Exception {
        User anna = register("anna");
        String users = "/api/v1/users/" + anna.id();

        String wallet = ok("POST", users + "/dashboards", anna, "{\"title\":\"Home\",\"description\":\"d\"}");
        long id = number(wallet, "$.id");
        String base = "/api/v1/dashboards/" + id;
        assertTrue(ok("GET", users + "/dashboards", anna, null).contains("Home"));
        ok("PUT", users + "/dashboards/" + id, anna, "{\"title\":\"Family\"}");
        // saving the profile with an empty password field keeps the old password
        ok("PUT", users, anna, "{\"userEmail\":\"anna@example.org\",\"userPassword\":\"\"}");
        login("anna");

        long category = number(ok("POST", base + "/categories", anna, "{\"name\":\"Food\",\"description\":\"d\"}"), "$.id");
        ok("POST", base + "/categories/" + category + "/priorities?priority=3", anna, null);
        ok("POST", base + "/budgets", anna, "{\"title\":\"May\",\"totalAmount\":500,\"startDate\":\"2027-05-01\",\"endDate\":\"2027-05-31\"}");
        long record = number(ok("POST", base + "/financial-records", anna,
                "{\"amount\":12.50,\"type\":\"EXPENSE\",\"date\":\"2027-05-02T10:00:00\",\"category\":{\"id\":" + category + "}}"), "$.id");
        ok("POST", base + "/financial-goals", anna, "{\"title\":\"Bike\",\"targetAmount\":900,\"currentAmount\":0,\"deadline\":\"2027-12-31\"}");
        assertTrue(ok("GET", base + "/financial-records", anna, null).contains("12.5"));
        assertEquals(1, (int) JsonPath.read(ok("GET", users + "/dashboards/" + id + "/members", anna, null), "$.length()"));
        ok("DELETE", base + "/financial-records/" + record, anna, null);
        ok("DELETE", users + "/dashboards/" + id, anna, null);
        assertFalse(ok("GET", users + "/dashboards", anna, null).contains("Family"));
    }

    @Test
    void anInvitedPersonMayLookButNotChange() throws Exception {
        User owner = register("olga");
        User guest = register("gleb");
        long id = number(ok("POST", "/api/v1/users/" + owner.id() + "/dashboards", owner, "{\"title\":\"Trip\"}"), "$.id");
        String link = JsonPath.read(ok("POST", "/api/v1/dashboards/" + id + "/invite-links", owner, null), "$.link");

        assertEquals("Access granted", ok("GET", "/api/v1/dashboards/" + id + "/invite-links/use/" + link, guest, null));
        ok("GET", "/api/v1/dashboards/" + id + "/categories", guest, null);
        assertEquals(403, send("POST", "/api/v1/dashboards/" + id + "/categories", guest, "{\"name\":\"x\"}").statusCode());

        // a member sets their own life role
        ok("POST", "/api/v1/users/" + guest.id() + "/dashboards/" + id + "/assign-role", guest, "{\"role\":\"STUDENT\"}");
        // the owner opening the link keeps every right
        ok("GET", "/api/v1/dashboards/" + id + "/invite-links/use/" + link, owner, null);
        ok("POST", "/api/v1/dashboards/" + id + "/categories", owner, "{\"name\":\"Hotel\"}");
        // adding a member who is already there changes nothing
        ok("POST", "/api/v1/users/" + owner.id() + "/dashboards/" + id + "/members/add", owner, "{\"usernameOrEmail\":\"gleb\"}");
        assertEquals(2, (int) JsonPath.read(ok("GET", "/api/v1/users/" + owner.id() + "/dashboards/" + id + "/members", owner, null), "$.length()"));
    }

    @Test
    void aStrangerGetsNothing() throws Exception {
        User victim = register("vera");
        User stranger = register("max");
        long wallet = number(ok("POST", "/api/v1/users/" + victim.id() + "/dashboards", victim, "{\"title\":\"Secret\"}"), "$.id");
        String base = "/api/v1/dashboards/" + wallet;
        long category = number(ok("POST", base + "/categories", victim, "{\"name\":\"Private\"}"), "$.id");
        long own = number(ok("POST", "/api/v1/users/" + stranger.id() + "/dashboards", stranger, "{\"title\":\"Mine\"}"), "$.id");
        String victimPath = "/api/v1/users/" + victim.id();

        assertAll(
                () -> assertRefused("GET", "/api/v1/users", stranger, null),
                () -> assertRefused("GET", "/users", stranger, null),
                () -> assertRefused("GET", victimPath, stranger, null),
                () -> assertRefused("PUT", victimPath, stranger, "{\"userPassword\":\"taken-over\"}"),
                () -> assertRefused("GET", base + "/financial-records", stranger, null),
                () -> assertRefused("POST", base + "/invite-links", stranger, null),
                () -> assertRefused("POST", victimPath + "/dashboards/" + wallet + "/assign-role", stranger, "{\"role\":\"CHILD\"}"),
                () -> assertRefused("POST", base + "/categories/" + category + "/priorities?priority=1", stranger, null),
                () -> assertRefused("POST", "/api/v1/dashboards/" + own + "/financial-records", stranger,
                        "{\"amount\":1,\"type\":\"EXPENSE\",\"date\":\"2027-05-02T10:00:00\",\"category\":{\"id\":" + category + "}}"),
                () -> assertRefused("DELETE", victimPath, stranger, null),
                () -> assertEquals(401, send("GET", base + "/categories", null, null).statusCode()),
                // and the victim can still sign in with their own password
                () -> assertNotEquals(null, login("vera")));
    }

    private record User(long id, String token) {
    }

    private User register(String name) throws Exception {
        HttpResponse<String> made = send("POST", "/api/auth/register", null,
                "{\"userName\":\"" + name + "\",\"userEmail\":\"" + name + "@example.com\",\"userPassword\":\"only-for-tests\"}");
        assertEquals(200, made.statusCode(), made.body());
        assertFalse(made.body().contains("$2a$"), "the password hash must not be sent back");
        String token = login(name);
        String payload = new String(Base64.getUrlDecoder().decode(token.split("\\.")[1]));
        return new User(((Number) JsonPath.read(payload, "$.userId")).longValue(), token);
    }

    private String login(String name) throws Exception {
        HttpResponse<String> in = send("POST", "/api/auth/login", null,
                "{\"userName\":\"" + name + "\",\"userPassword\":\"only-for-tests\"}");
        assertEquals(200, in.statusCode(), in.body());
        return JsonPath.read(in.body(), "$.jwt");
    }

    private void assertRefused(String method, String path, User who, String body) throws Exception {
        int status = send(method, path, who, body).statusCode();
        assertTrue(status >= 400, method + " " + path + " answered " + status);
    }

    private String ok(String method, String path, User who, String body) throws Exception {
        HttpResponse<String> answer = send(method, path, who, body);
        assertTrue(answer.statusCode() < 300, method + " " + path + " answered " + answer.statusCode() + " " + answer.body());
        return answer.body();
    }

    private static long number(String json, String path) {
        return ((Number) JsonPath.read(json, path)).longValue();
    }

    private HttpResponse<String> send(String method, String path, User who, String body) throws Exception {
        HttpRequest.Builder request = HttpRequest.newBuilder(URI.create("http://localhost:" + port + path))
                .header("Content-Type", "application/json")
                .method(method, body == null ? HttpRequest.BodyPublishers.noBody() : HttpRequest.BodyPublishers.ofString(body));
        if (who != null) {
            request.header("Authorization", "Bearer " + who.token());
        }
        return http.send(request.build(), HttpResponse.BodyHandlers.ofString());
    }
}
