package nserag.queryservice.ask;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.kafka.core.KafkaTemplate;
import org.springframework.stereotype.Component;

@Component
public class AnswerPublisher {

	private static final Logger log = LoggerFactory.getLogger(AnswerPublisher.class);
	private static final String TOPIC = "nse.qa.answered";

	private final KafkaTemplate<String, QuestionAnswered> kafka;

	AnswerPublisher(KafkaTemplate<String, QuestionAnswered> kafka) {
		this.kafka = kafka;
	}

	/** Fire and forget. A broker problem must never fail the user's answer. */
	public void publish(QuestionAnswered event) {
		kafka.send(TOPIC, event.docId(), event)
				.whenComplete((result, ex) -> {
					if (ex != null) {
						log.warn("could not publish answer for {}", event.docId(), ex);
					}
				});
	}
}