package dev.archivo.plus;

import org.json.JSONObject;
import org.junit.Test;

import java.io.StringReader;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertThrows;
import static org.junit.Assert.assertTrue;

public class ClassificationTest {
    @Test public void requestUsesImageStrictSchemaAndPlanFlags() throws Exception {
        JSONObject request = OpenAi.classificationRequest("fixture-model", null, new byte[] {1, 2, 3});
        assertTrue(request.getBoolean("stream"));
        assertFalse(request.getBoolean("store"));
        assertFalse(request.has("max_output_tokens"));
        assertTrue(request.getJSONObject("text").getJSONObject("format").getBoolean("strict"));
        JSONObject image = request.getJSONArray("input").getJSONObject(0).getJSONArray("content").getJSONObject(1);
        assertEquals("input_image", image.getString("type"));
        assertEquals("data:image/jpeg;base64,AQID", image.getString("image_url"));
    }

    @Test public void textCaptureUsesTheSameSchemaWithoutAnImage() throws Exception {
        JSONObject request = OpenAi.classificationRequest("fixture-model", "Explore coastal birds", null);
        var content = request.getJSONArray("input").getJSONObject(0).getJSONArray("content");
        assertEquals(1, content.length());
        assertEquals("Explore coastal birds", content.getJSONObject(0).getString("text"));
        assertTrue(request.getJSONObject("text").getJSONObject("format").getBoolean("strict"));
    }

    @Test public void acceptsCompletedSchemaResultAndNullableEntities() throws Exception {
        JSONObject result = OpenAi.readClassification(new StringReader(
                "data: {\"type\":\"response.created\"}\r\n\r\n"
                        + completed(new JSONObject().put("title", "Paper Satellites").put("category", "music")
                        .put("subject", "Paper Satellites").put("creator", JSONObject.NULL))));
        assertEquals("music", result.getString("category"));
        assertEquals("Paper Satellites", result.getString("subject"));
        assertTrue(result.isNull("creator"));
    }

    @Test public void rejectsInvalidCategoriesAndUnexpectedFields() throws Exception {
        JSONObject fixture = new JSONObject().put("title", "A title").put("category", "invalid")
                .put("subject", JSONObject.NULL).put("creator", JSONObject.NULL);
        assertThrows(OpenAi.Failure.class,
                () -> OpenAi.readClassification(new StringReader(completed(fixture))));
        fixture.put("category", "other").put("extra", "unexpected");
        assertThrows(OpenAi.Failure.class,
                () -> OpenAi.readClassification(new StringReader(completed(fixture))));
    }

    @Test public void surfacesLimitsAndInterruptedStreams() {
        OpenAi.Failure limit = assertThrows(OpenAi.Failure.class, () -> OpenAi.readClassification(new StringReader(
                "data: {\"type\":\"response.failed\",\"response\":{\"error\":{"
                        + "\"code\":\"subscription_sharing_usage_limit_exceeded\"}}}\n\n")));
        assertTrue(limit.getMessage().contains("Settings"));
        assertThrows(OpenAi.Failure.class, () -> OpenAi.readClassification(new StringReader(
                "data: {\"type\":\"response.created\"}\n\n")));
    }

    private String completed(JSONObject value) throws Exception {
        JSONObject part = new JSONObject().put("type", "output_text").put("text", value.toString());
        JSONObject message = new JSONObject().put("type", "message").put("content", new org.json.JSONArray().put(part));
        JSONObject response = new JSONObject().put("output", new org.json.JSONArray().put(message));
        return "event: response.completed\ndata: "
                + new JSONObject().put("type", "response.completed").put("response", response) + "\n\n";
    }
}
