package leitura;

import java.io.Serializable;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;

public class LeituraSensor implements Serializable {

    private static final long serialVersionUID = 1L;

    private String idDispositivo;
    private LocalDateTime timeStamp;

    private double temperatura;
    private double umidade;

    private double CO2;
    private double CO;
    private double NO2;
    private double SO2;

    private double pm25;
    private double pm10;


    private double ruido;
    private double radiacaoUV;

    public LeituraSensor(String idDispositivo, double CO2, double CO, double NO2, double SO2,
                         double pm25, double pm10, double temperatura, double umidade,
                         double radiacaoUV, double ruido) {
        this.idDispositivo = idDispositivo;
        this.timeStamp = LocalDateTime.now();
        this.CO2 = CO2;
        this.CO = CO;
        this.NO2 = NO2;
        this.SO2 = SO2;
        this.pm25 = pm25;
        this.pm10 = pm10;
        this.temperatura = temperatura;
        this.umidade = umidade;
        this.radiacaoUV = radiacaoUV;
        this.ruido = ruido;
    }

    public String getIdDispositivo() {return idDispositivo;}
    public LocalDateTime getTimeStamp() {return timeStamp;}
    public double getNO2() {return NO2;}
    public double getCO() {return CO;}
    public double getCO2() {return CO2;}
    public double getSO2() {return SO2;}
    public double getPm25() {return pm25;}
    public double getPm10() {return pm10;}
    public double getUmidade() {return umidade;}
    public double getTemperatura() {return temperatura;}
    public double getRuido() {return ruido;}
    public double getRadiacaoUV() {return radiacaoUV;}

    @Override
    public String toString() {
        DateTimeFormatter fmt = DateTimeFormatter.ofPattern("dd/MM HH:mm:ss");

        return String.format(
                "--- LEITURA SENSOR ---\n" +
                        "ID: %s | Data: %s\n" +
                        "Temp: %.1f °C | Umid: %.1f %%\n" +
                        "Gases (ppm) -> CO2: %.1f | CO: %.1f | NO2: %.1f | SO2: %.1f\n" +
                        "Partículas (µg/m³) -> PM2.5: %.1f | PM10: %.1f\n" +
                        "Outros -> Ruído: %.1f dB | UV: %.1f\n" +
                        "----------------------",
                idDispositivo,
                timeStamp.format(fmt),
                temperatura,
                umidade,
                CO2, CO, NO2, SO2,
                pm25, pm10,
                ruido,
                radiacaoUV
        );
    }
}
