package Event.Java.backend;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.concurrent.ThreadLocalRandom;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import org.springframework.test.web.servlet.RequestBuilder;
import org.springframework.test.web.servlet.ResultActions;

import com.jayway.jsonpath.JsonPath;

@SpringBootTest
@AutoConfigureMockMvc
class ApplicationTests {
	@Autowired
	private MockMvc mockMvc;

	@Autowired
	private EventRepository eventRepository;

	private final Map<String, RequestTiming> requestTimings = new LinkedHashMap<>();

	@BeforeEach
	void clearEvents() {
		eventRepository.findAll().forEach(event -> eventRepository.removeById(event.id()));
		requestTimings.clear();
	}

	@AfterEach
	void printRequestTimingSummary() {
		if (requestTimings.isEmpty()) {
			return;
		}

		System.out.println("API request timing summary:");
		requestTimings.forEach((operation, timing) -> System.out.printf(
				"  %s: %d requests, total %,d ns, average %,d ns%n",
				operation, timing.requestCount, timing.totalNanos, timing.totalNanos / timing.requestCount));
	}

	/** Verifies events are listed in FIFO order and can be deleted. */
	@Test
	void eventsAreReturnedInFifoOrderAndCanBeRemoved() throws Exception {
		String firstId = createEvent("First event", "First description");
		String secondId = createEvent("Second event", "Second description");

		mockMvc.perform(get("/api/events"))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$[0].id").value(firstId))
				.andExpect(jsonPath("$[0].name").value("First event"))
				.andExpect(jsonPath("$[1].id").value(secondId))
				.andExpect(jsonPath("$[1].name").value("Second event"));

		mockMvc.perform(get("/api/events/{id}", secondId))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.id").value(secondId))
				.andExpect(jsonPath("$.name").value("Second event"));

		mockMvc.perform(delete("/api/events/{id}", firstId))
				.andExpect(status().isNoContent());

		mockMvc.perform(get("/api/events"))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$[0].id").value(secondId));

		mockMvc.perform(delete("/api/events/{id}", secondId))
				.andExpect(status().isNoContent());

		mockMvc.perform(get("/api/events/{id}", secondId))
				.andExpect(status().isNotFound());
	}

	/** Verifies advancing the queue removes only its head and preserves the remaining order. */
	@Test
	void advancingQueueRemovesFirstEventAndMovesRemainingEventsForward() throws Exception {
		String firstId = createEvent("First event", "First description");
		String secondId = createEvent("Second event", "Second description");
		String thirdId = createEvent("Third event", "Third description");

		mockMvc.perform(delete("/api/events/first"))
				.andExpect(status().isNoContent());

		mockMvc.perform(get("/api/events"))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.length()").value(2))
				.andExpect(jsonPath("$[0].id").value(secondId))
				.andExpect(jsonPath("$[1].id").value(thirdId));

		mockMvc.perform(get("/api/events/{id}", firstId))
				.andExpect(status().isNotFound());
		mockMvc.perform(delete("/api/events/first"))
				.andExpect(status().isNoContent());
		mockMvc.perform(delete("/api/events/first"))
				.andExpect(status().isNoContent());
		mockMvc.perform(delete("/api/events/first"))
				.andExpect(status().isNotFound());
	}

	/** Exercises event creation, random ID deletion, and queue traversal at increasing sizes. */
	@Test
	void eventApiPerformanceAtIncreasingEventCounts() throws Exception {
		for (int eventCount : new int[] { 100, 500, 1000 }) {
			runTimedEventScenario(eventCount);
		}
	}

	/** Verifies event titles are required while event dates are not part of creation. */
	@Test
	void eventTitleIsRequiredAndEventDateIsNotPartOfTheRequest() throws Exception {
		mockMvc.perform(post("/api/events")
				.contentType("application/json")
				.content("""
						{"description":"Description without an event title"}
						"""))
				.andExpect(status().isBadRequest());

		MvcResult created = mockMvc.perform(post("/api/events")
				.contentType("application/json")
				.content("""
						{"name":"Event without a date","description":"No date is required"}
						"""))
				.andExpect(status().isCreated())
				.andExpect(jsonPath("$.name").value("Event without a date"))
				.andExpect(jsonPath("$.description").value("No date is required"))
				.andExpect(jsonPath("$.createdAt").isNotEmpty())
				.andReturn();
		String id = extractId(created);
		mockMvc.perform(delete("/api/events/{id}", id)).andExpect(status().isNoContent());
	}

	private void runTimedEventScenario(int eventCount) throws Exception {
		String scenario = eventCount + " events";
		Map<Integer, String> eventIds = new HashMap<>(eventCount);

		for (int index = 0; index < eventCount; index++) {
			MvcResult created = timedRequest(scenario + ": POST /api/events",
					post("/api/events")
							.contentType("application/json")
							.content("""
									{"name":"Generated event %d","description":"Performance test event"}
									""".formatted(index)))
					.andExpect(status().isCreated())
					.andReturn();
			eventIds.put(index, extractId(created));
		}

		timedRequest(scenario + ": GET /api/events", get("/api/events"))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.length()").value(eventCount));

		int randomIndex = ThreadLocalRandom.current().nextInt(eventCount);
		String randomlySelectedId = eventIds.get(randomIndex);
		timedRequest(scenario + ": DELETE /api/events/{id} (HashMap selection)",
				delete("/api/events/{id}", randomlySelectedId))
				.andExpect(status().isNoContent());

		timedRequest(scenario + ": GET /api/events after random deletion", get("/api/events"))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.length()").value(eventCount - 1));

		for (int index = 1; index < eventCount; index++) {
			timedRequest(scenario + ": DELETE /api/events/first (linked-list advance)",
					delete("/api/events/first"))
					.andExpect(status().isNoContent());
		}
	}

	private ResultActions timedRequest(String operation, RequestBuilder request) throws Exception {
		long startedAt = System.nanoTime();
		ResultActions result = mockMvc.perform(request);
		long elapsedNanos = System.nanoTime() - startedAt;

		RequestTiming timing = requestTimings.computeIfAbsent(operation, ignored -> new RequestTiming());
		timing.requestCount++;
		timing.totalNanos += elapsedNanos;
		System.out.printf("%s: %,d ns%n", operation, elapsedNanos);
		return result;
	}

	/** Posts an event and returns the ID from the created response. */
	private String createEvent(String name, String description) throws Exception {
		MvcResult result = mockMvc.perform(post("/api/events")
				.contentType("application/json")
				.content("""
						{"name":"%s","description":"%s"}
						""".formatted(name, description)))
				.andExpect(status().isCreated())
				.andReturn();
		return extractId(result);
	}

	/** Extracts the created event ID from an HTTP response body. */
	private String extractId(MvcResult result) throws Exception {
		return JsonPath.read(result.getResponse().getContentAsString(), "$.id");
	}

	private static final class RequestTiming {
		private int requestCount;
		private long totalNanos;
	}
}
