export function getPlantDoctorGuidance({
  symptoms = "",
  language = "en",
  crop = "",
}) {
  const isKannada = language === "kn";

  if (!symptoms.trim()) {
    return isKannada
      ? "ದಯವಿಟ್ಟು ಸಸ್ಯದ ಲಕ್ಷಣಗಳನ್ನು ನಮೂದಿಸಿ."
      : "Please describe the plant symptoms.";
  }

  return isKannada
    ? `ಬೆಳೆ: ${crop || "ಗೊತ್ತಿಲ್ಲ"}. ಲಕ್ಷಣಗಳು: ${symptoms}. ಸ್ಥಳೀಯ ಕೃಷಿ ತಜ್ಞರ ಸಲಹೆ ಪಡೆಯಿರಿ.`
    : `Crop: ${crop || "Unknown"}. Symptoms: ${symptoms}. Please consult a local agricultural expert for confirmation.`;
}