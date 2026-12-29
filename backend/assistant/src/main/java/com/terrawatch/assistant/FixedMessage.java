package com.terrawatch.assistant;

import com.terrawatch.messages.AlertFacts;
import com.terrawatch.messages.HeatLevel;

/** The text that is always there: no waiting, no cost, no surprises. */
final class FixedMessage {

	private FixedMessage() {
	}

	static AlertMessage of(AlertFacts alert) {
		boolean extreme = alert.level() == HeatLevel.EXTREME_DANGER;
		AlertWords english = AlertWords.english(alert);
		AlertWords bangla = AlertWords.bangla(alert);
		return new AlertMessage("""
				%s heat is expected from %s to %s. It can feel like %s °C, even in the shade. \
				Do not do heavy work during this time. Drink water every 20 minutes, even if you are not thirsty. \
				Take breaks in the shade and watch out for each other. If someone is confused or faints, call for \
				help at once and cool them with water.""".formatted(extreme ? "Extremely dangerous" : "Dangerous",
				english.from(), english.until(), english.feelsLike()), """
				%s থেকে %s পর্যন্ত %s গরম পড়তে পারে। ছায়াতেও %s ডিগ্রি সেলসিয়াসের মতো গরম লাগতে পারে। \
				এই সময়ে ভারী কাজ করবেন না। তৃষ্ণা না পেলেও প্রতি ২০ মিনিটে পানি পান করুন। \
				ছায়ায় বিশ্রাম নিন এবং একে অপরের দিকে খেয়াল রাখুন। কেউ এলোমেলো কথা বললে বা অজ্ঞান হয়ে গেলে \
				সঙ্গে সঙ্গে সাহায্য ডাকুন এবং পানি দিয়ে তার শরীর ঠান্ডা করুন।""".formatted(bangla.from(), bangla.until(),
				extreme ? "অত্যন্ত বিপজ্জনক" : "বিপজ্জনক", bangla.feelsLike()), false);
	}

}
