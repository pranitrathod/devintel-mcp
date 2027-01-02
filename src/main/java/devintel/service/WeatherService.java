package devintel.service;

import com.fasterxml.jackson.databind.*;
import java.net.*;
import java.net.http.*;
import java.nio.charset.StandardCharsets;
import java.time.*;
import java.util.regex.Pattern;
import org.springframework.stereotype.Service;

@Service
public class WeatherService {
  // Only an explicit city request may make a network call. Never forward chat history.
  private static final Pattern CITY =
      Pattern.compile(
          "(?i)^(?:(?:how(?:'s|s| is)|what(?:'s|s| is)|show me|get|tell me) )?(?:the )?(?:current"
              + " )?weather(?: like)? (?:in|for|at) ([\\p{L} '-]{2,48}?)(?: today| right now|"
              + " now)?[?.!]*$");
  private final HttpClient http =
      HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(4)).build();
  private final ObjectMapper mapper;

  public WeatherService(ObjectMapper mapper) {
    this.mapper = mapper;
  }

  public static String city(String question) {
    var match = CITY.matcher(question);
    if (!match.matches()) return "";
    String name = match.group(1).strip();
    if (name.matches(
        "(?i).*\\b(and|then|tomorrow|next|password|token|my|here|week|yesterday)\\b.*")) return "";
    return name;
  }

  public String current(String question) {
    String name = city(question);
    if (name.isBlank())
      return "Which city? Ask “Weather in Mumbai” for current conditions. The city and coordinates"
                 + " are sent to Open-Meteo.";
    try {
      var place =
          read("https://geocoding-api.open-meteo.com/v1/search?name="
                  + URLEncoder.encode(name, StandardCharsets.UTF_8)
                  + "&count=1")
              .path("results")
              .path(0);
      if (!place.path("latitude").isNumber() || !place.path("longitude").isNumber())
        return "No city found. Try the nearest major city.";
      var now =
          read("https://api.open-meteo.com/v1/forecast?latitude="
                  + place.get("latitude")
                  + "&longitude="
                  + place.get("longitude")
                  + "&current=temperature_2m,precipitation,wind_speed_10m")
              .path("current");
      var time = LocalDateTime.parse(now.path("time").asText()).toInstant(ZoneOffset.UTC);
      if (Duration.between(time, Instant.now()).abs().toMinutes() > 90
          || !now.path("temperature_2m").isNumber()
          || !now.path("wind_speed_10m").isNumber()
          || !now.path("precipitation").isNumber())
        return "Open-Meteo returned stale or incomplete conditions. Try again later.";
      return place.path("name").asText()
          + ", "
          + place.path("country").asText()
          + " • "
          + now.get("temperature_2m")
          + " °C, precipitation "
          + now.get("precipitation")
          + " mm, wind "
          + now.get("wind_speed_10m")
          + " km/h.\nOpen-Meteo • "
          + time;
    } catch (InterruptedException e) {
      Thread.currentThread().interrupt();
      return "Weather request interrupted.";
    } catch (Exception e) {
      return "Live weather unavailable. Check your network or try Open-Meteo later.";
    }
  }

  private JsonNode read(String url) throws Exception {
    var request = HttpRequest.newBuilder(URI.create(url)).timeout(Duration.ofSeconds(18)).build();
    var response = http.send(request, HttpResponse.BodyHandlers.ofString());
    if (response.statusCode() != 200) throw new java.io.IOException();
    return mapper.readTree(response.body());
  }
}
