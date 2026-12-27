package inventionmod.workshop;

import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.Duration;
import java.util.Collection;
import java.util.List;
import java.util.Map;
import java.util.concurrent.CompletableFuture;

import com.google.gson.Gson;
import org.jspecify.annotations.Nullable;

import inventionmod.invention.Invention;
import inventionmod.table.AxisChoices;

/** Talks to the shared workshop over the internet. Nothing here makes the game wait. */
class WorkshopConnection {
	private static final Gson GSON = new Gson();
	private static final Duration LONGEST_WAIT = Duration.ofSeconds(20);

	private final HttpClient httpClient = HttpClient.newBuilder().connectTimeout(LONGEST_WAIT).build();
	private final String address;

	static class InventAnswer {
		String status = "failed";
		String message = "";
		@Nullable Invention invention;
	}

	static class InventionList {
		String bookId = "";
		List<Invention> inventions = List.of();
	}

	/** What the workshop says about a recipe. Things that it does not know are missing. */
	static class AxesAnswer {
		@Nullable Double rarity;
		@Nullable UsedAxes used;
	}

	static class UsedAxes {
		int weirdness;
		String impact = "";
		@Nullable Double rarity;
		@Nullable String relatedItem;
	}

	/** What each invention was made with, by its id. Those from before there were dice are missing. */
	static class UsedAxesList {
		Map<String, UsedAxes> axes = Map.of();
	}

	WorkshopConnection(String address) {
		this.address = address.endsWith("/") ? address.substring(0, address.length() - 1) : address;
	}

	CompletableFuture<InventAnswer> requestInvention(List<List<String>> recipe, AxisChoices choices) {
		return send(post("/inventions", Map.of("recipe", recipe, "choices", choices.listChosen())), InventAnswer.class);
	}

	CompletableFuture<AxesAnswer> findAxes(List<List<String>> recipe) {
		return send(post("/axes", Map.of("recipe", recipe)), AxesAnswer.class);
	}

	CompletableFuture<UsedAxesList> findUsedAxes(Collection<String> inventionIds) {
		return send(post("/axes/used", Map.of("ids", inventionIds)), UsedAxesList.class);
	}

	CompletableFuture<InventionList> findChangesAfter(long changeNumber) {
		HttpRequest request = startRequest("/inventions?after=" + changeNumber).GET().build();
		return send(request, InventionList.class);
	}

	void reportProblem(Invention invention, String problem) {
		send(post("/inventions/" + invention.id + "/problems", Map.of("revision", invention.revision, "error", problem)), Object.class);
	}

	private HttpRequest post(String path, Object body) {
		return startRequest(path)
				.header("Content-Type", "application/json")
				.POST(HttpRequest.BodyPublishers.ofString(GSON.toJson(body)))
				.build();
	}

	private HttpRequest.Builder startRequest(String path) {
		return HttpRequest.newBuilder(URI.create(address + path)).timeout(LONGEST_WAIT);
	}

	private <T> CompletableFuture<T> send(HttpRequest request, Class<T> answerType) {
		return httpClient.sendAsync(request, HttpResponse.BodyHandlers.ofString())
				.thenApply(response -> GSON.fromJson(response.body(), answerType));
	}
}
