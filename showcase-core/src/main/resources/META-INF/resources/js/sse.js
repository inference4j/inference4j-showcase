/**
 * Reads a Server-Sent Events POST response stream safely across Spring Boot, Quarkus, and Micronaut.
 * Buffers multi-line {@code data:} fields until the blank event-delimiter line and strips the optional
 * single space after {@code data:} per the W3C SSE spec.
 */
async function readSseEvents(response, handlers) {
	const reader = response.body.getReader();
	const decoder = new TextDecoder();
	let buffer = '';
	let eventName = '';
	let dataLines = [];

	function dispatch() {
		if (!eventName && dataLines.length === 0) return;
		const name = eventName || 'message';
		const raw = dataLines.join('\n');
		eventName = '';
		dataLines = [];
		const handler = handlers[name];
		if (!handler) return;
		let payload = raw;
		try {
			payload = JSON.parse(raw);
		} catch (_) {
			// Non-JSON payload (e.g. legacy plain-text error)
		}
		handler(payload);
	}

	while (true) {
		const { done, value } = await reader.read();
		if (done) break;
		buffer += decoder.decode(value, { stream: true });
		const lines = buffer.split(/\r?\n/);
		buffer = lines.pop();
		for (const line of lines) {
			if (line.startsWith('event:')) {
				eventName = line.slice(6).trim();
			} else if (line.startsWith('data:')) {
				const valuePart = line.slice(5);
				dataLines.push(valuePart.startsWith(' ') ? valuePart.slice(1) : valuePart);
			} else if (line === '') {
				dispatch();
			}
		}
	}
	if (buffer.startsWith('data:')) {
		const valuePart = buffer.slice(5);
		dataLines.push(valuePart.startsWith(' ') ? valuePart.slice(1) : valuePart);
	}
	dispatch();
}
