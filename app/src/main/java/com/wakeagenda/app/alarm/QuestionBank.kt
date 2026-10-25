package com.wakeagenda.app.alarm

import com.wakeagenda.app.i18n.AppLanguage
import com.wakeagenda.app.i18n.LanguageManager
import java.time.LocalDate
import java.time.YearMonth

/**
 * Pregunta de banco: enunciado, respuesta correcta y tres opciones incorrectas.
 *
 * [expires] es opcional: las preguntas cuya respuesta puede cambiar con el tiempo (cargos, cifras, hechos de
 * actualidad) llevan la última fecha en que siguen siendo válidas y dejan de salir después de ella. [asOf] es el mes en
 * que se comprobó el dato y se muestra junto al enunciado. [topic] es el artículo de Wikipedia que explica el tutor.
 */
internal class BankItem(
    val text: String,
    val correct: String,
    val wrong: List<String>,
    val expires: LocalDate? = null,
    val topic: String? = null,
    val asOf: YearMonth? = null,
) {
    /** Tipo de pregunta (sus primeras palabras): sirve para no repetir la misma plantilla una y otra vez. */
    val family: String by lazy(LazyThreadSafetyMode.NONE) { QuestionPicker.family(text) }

    fun isValidOn(today: LocalDate): Boolean = expires == null || !today.isAfter(expires)
}

/**
 * Bancos de preguntas por categoría escritos a mano en código: solo hechos estables. Las categorías de política,
 * geopolítica y actualidad viven en assets/ (ver BankLoader) porque admiten preguntas con fecha de caducidad.
 * Cada elemento debe tener exactamente 3 opciones incorrectas, todas distintas de la correcta.
 */
internal object QuestionBank {

    val general = listOf(
        BankItem("¿Cuál es el planeta más grande del Sistema Solar?", "Júpiter", listOf("Saturno", "Neptuno", "La Tierra")),
        BankItem("¿Cuál es el océano más grande del planeta?", "Pacífico", listOf("Atlántico", "Índico", "Ártico")),
        BankItem("¿Qué elemento químico tiene el símbolo O?", "Oxígeno", listOf("Oro", "Osmio", "Hidrógeno")),
        BankItem("¿Cuántos jugadores de cada equipo hay en el campo en un partido de fútbol?", "11", listOf("9", "10", "12")),
        BankItem("¿En qué año llegó el ser humano a la Luna por primera vez?", "1969", listOf("1959", "1965", "1972")),
        BankItem("¿Cuántos días tiene un año bisiesto?", "366", listOf("365", "364", "367")),
        BankItem("¿Qué metal es líquido a temperatura ambiente?", "Mercurio", listOf("Plomo", "Hierro", "Cobre")),
        BankItem("¿Cuántos colores se distinguen tradicionalmente en el arcoíris?", "7", listOf("5", "6", "8")),
        BankItem("¿Cuántos meses tiene un año?", "12", listOf("10", "11", "13")),
        BankItem("¿Cuántas horas tiene un día?", "24", listOf("12", "36", "48")),
        BankItem("¿Cuántos minutos tiene una hora?", "60", listOf("30", "90", "100")),
        BankItem("¿Cuántas estaciones tiene el año?", "4", listOf("3", "5", "6")),
        BankItem("¿Qué color resulta de mezclar azul y amarillo?", "Verde", listOf("Morado", "Naranja", "Marrón")),
        BankItem("¿Qué color resulta de mezclar rojo y blanco?", "Rosa", listOf("Verde", "Gris", "Azul")),
        BankItem("¿Con qué ingrediente principal se hace el queso?", "Leche", listOf("Huevo", "Harina", "Aceite")),
        BankItem("¿Qué fruto da el olivo?", "La aceituna", listOf("La almendra", "La uva", "La nuez")),
        BankItem("¿De qué país es originaria la pizza?", "Italia", listOf("Grecia", "España", "Francia")),
        BankItem("¿Cuántos lados tiene un hexágono?", "6", listOf("5", "7", "8")),
        BankItem("¿Cuántos lados tiene un triángulo?", "3", listOf("2", "4", "5")),
        BankItem("¿Cuántos grados tiene un ángulo recto?", "90", listOf("45", "100", "180")),
        BankItem("¿Qué instrumento se usa para medir la temperatura?", "Termómetro", listOf("Barómetro", "Higrómetro", "Sismógrafo")),
        BankItem("¿Cuántos dientes tiene un adulto con todas sus muelas del juicio?", "32", listOf("28", "30", "36")),
        BankItem("¿Cuántas cuerdas tiene un violín?", "4", listOf("3", "5", "6")),
        BankItem("¿Cuántas cuerdas tiene una guitarra clásica?", "6", listOf("4", "5", "7")),
        BankItem("¿Cuántos kilómetros tiene una maratón?", "42,195 km", listOf("21,097 km", "36,5 km", "50 km")),
        BankItem("¿Qué día de la semana va justo después del jueves?", "Viernes", listOf("Miércoles", "Sábado", "Lunes")),
        BankItem("¿Cuál es el mes más corto del año?", "Febrero", listOf("Abril", "Junio", "Septiembre")),
        BankItem("¿Cuántos centímetros hay en un metro?", "100", listOf("10", "50", "1.000")),
        BankItem("¿Cuántos gramos hay en un kilo?", "1.000", listOf("100", "500", "10.000")),
        BankItem("¿Qué órgano bombea la sangre por el cuerpo?", "El corazón", listOf("El pulmón", "El hígado", "El riñón")),
    )

    val geography = listOf(
        BankItem("¿Cuál es la capital de Francia?", "París", listOf("Berlín", "Roma", "Lisboa")),
        BankItem("¿Cuál es la capital de Japón?", "Tokio", listOf("Kioto", "Osaka", "Seúl")),
        BankItem("¿Cuál es la capital de Italia?", "Roma", listOf("Milán", "Venecia", "Nápoles")),
        BankItem("¿Cuál es la capital de Alemania?", "Berlín", listOf("Múnich", "Hamburgo", "Fráncfort")),
        BankItem("¿Cuál es la capital de Portugal?", "Lisboa", listOf("Oporto", "Coímbra", "Faro")),
        BankItem("¿Cuál es la capital de Australia?", "Canberra", listOf("Sídney", "Melbourne", "Perth")),
        BankItem("¿Cuál es la capital de Canadá?", "Ottawa", listOf("Toronto", "Vancouver", "Montreal")),
        BankItem("¿Cuál es la capital de Brasil?", "Brasilia", listOf("Río de Janeiro", "São Paulo", "Salvador")),
        BankItem("¿Cuál es la capital de Argentina?", "Buenos Aires", listOf("Córdoba", "Rosario", "Mendoza")),
        BankItem("¿Cuál es la capital de Egipto?", "El Cairo", listOf("Alejandría", "Luxor", "Guiza")),
        BankItem("¿Cuál es la capital de Grecia?", "Atenas", listOf("Salónica", "Esparta", "Corinto")),
        BankItem("¿Cuál es la capital de Marruecos?", "Rabat", listOf("Casablanca", "Marrakech", "Fez")),
        BankItem("¿Cuál es la capital de Turquía?", "Ankara", listOf("Estambul", "Esmirna", "Antalya")),
        BankItem("¿Cuál es la capital de Suiza?", "Berna", listOf("Zúrich", "Ginebra", "Basilea")),
        BankItem("¿Cuál es la capital de Cuba?", "La Habana", listOf("Santiago de Cuba", "Varadero", "Camagüey")),
        BankItem("¿Cuál es la capital de México?", "Ciudad de México", listOf("Guadalajara", "Monterrey", "Cancún")),
        BankItem("¿Cuál es la capital de Perú?", "Lima", listOf("Cuzco", "Arequipa", "Quito")),
        BankItem("¿Cuál es la capital de Chile?", "Santiago", listOf("Valparaíso", "Concepción", "Lima")),
        BankItem("¿Cuál es la capital de Austria?", "Viena", listOf("Salzburgo", "Graz", "Innsbruck")),
        BankItem("¿Cuál es la capital de Noruega?", "Oslo", listOf("Bergen", "Estocolmo", "Copenhague")),
        BankItem("¿En qué país se encuentran las pirámides de Giza?", "Egipto", listOf("México", "Perú", "Sudán")),
        BankItem("¿Qué río atraviesa París?", "El Sena", listOf("El Támesis", "El Rin", "El Danubio")),
        BankItem("¿Cuál es el río más largo de la península ibérica?", "El Tajo", listOf("El Ebro", "El Duero", "El Guadalquivir")),
        BankItem("¿Cuál es la montaña más alta de España?", "El Teide", listOf("El Mulhacén", "El Aneto", "El Almanzor")),
        BankItem("¿Qué continente tiene más países?", "África", listOf("Asia", "Europa", "América")),
        BankItem("¿Cuál es el mayor desierto cálido del mundo?", "El Sáhara", listOf("El Gobi", "El Kalahari", "El Atacama")),
        BankItem("¿Cuál es el río más caudaloso del mundo?", "El Amazonas", listOf("El Nilo", "El Misisipi", "El Yangtsé")),
        BankItem("¿Cuál es el país más grande del mundo por superficie?", "Rusia", listOf("Canadá", "China", "Estados Unidos")),
        BankItem("¿Qué mar baña la costa este de España?", "El Mediterráneo", listOf("El Cantábrico", "El Báltico", "El Negro")),
        BankItem("¿Cuál es la isla más grande del mundo?", "Groenlandia", listOf("Madagascar", "Borneo", "Nueva Guinea")),
        BankItem("¿Qué cordillera separa España de Francia?", "Los Pirineos", listOf("Los Alpes", "Los Cárpatos", "Los Apeninos")),
        BankItem("¿En qué continente está Kenia?", "África", listOf("Asia", "Oceanía", "América")),
        BankItem("¿Cuál es la isla más grande de las Baleares?", "Mallorca", listOf("Menorca", "Ibiza", "Formentera")),
        BankItem("¿Qué estrecho separa España de África?", "El de Gibraltar", listOf("El Bósforo", "El de Magallanes", "El de Ormuz")),
        BankItem("¿Qué comunidad autónoma tiene por capital Zaragoza?", "Aragón", listOf("Navarra", "La Rioja", "Cataluña")),
    )

    val history = listOf(
        BankItem("¿En qué año llegó Cristóbal Colón a América?", "1492", listOf("1482", "1502", "1512")),
        BankItem("¿En qué año comenzó la Revolución Francesa?", "1789", listOf("1769", "1799", "1812")),
        BankItem("¿Quién fue el primer presidente de Estados Unidos?", "George Washington", listOf("Abraham Lincoln", "Thomas Jefferson", "John Adams")),
        BankItem("¿En qué año terminó la Segunda Guerra Mundial?", "1945", listOf("1939", "1941", "1950")),
        BankItem("¿En qué año cayó el Muro de Berlín?", "1989", listOf("1979", "1991", "1961")),
        BankItem("¿Qué civilización construyó Machu Picchu?", "La inca", listOf("La maya", "La azteca", "La olmeca")),
        BankItem("¿Qué civilización construyó las pirámides de Giza?", "La egipcia", listOf("La romana", "La griega", "La persa")),
        BankItem("¿Quién fue el primer hombre en pisar la Luna?", "Neil Armstrong", listOf("Buzz Aldrin", "Yuri Gagarin", "John Glenn")),
        BankItem("¿Quién fue el primer ser humano en viajar al espacio?", "Yuri Gagarin", listOf("Neil Armstrong", "Alan Shepard", "Buzz Aldrin")),
        BankItem("¿En qué año se aprobó la Constitución española vigente?", "1978", listOf("1975", "1981", "1986")),
        BankItem("¿Qué ciudad romana quedó sepultada por la erupción del Vesubio en el año 79?", "Pompeya", listOf("Atenas", "Cartago", "Troya")),
        BankItem("¿Quién descubrió la penicilina?", "Alexander Fleming", listOf("Louis Pasteur", "Marie Curie", "Robert Koch")),
        BankItem("¿En qué país comenzó la Revolución Industrial?", "Gran Bretaña", listOf("Francia", "Alemania", "España")),
        BankItem("¿En qué año se hundió el Titanic?", "1912", listOf("1905", "1918", "1922")),
        BankItem("¿En qué año empezaron a circular los billetes y monedas de euro?", "2002", listOf("1999", "2000", "2004")),
        BankItem("¿Qué expedición completó la primera vuelta al mundo?", "La de Magallanes y Elcano", listOf("La de Colón", "La de Vasco da Gama", "La de Francis Drake")),
        BankItem("¿Qué rey español abdicó en 2014?", "Juan Carlos I", listOf("Felipe VI", "Alfonso XIII", "Carlos IV")),
        BankItem("¿En qué siglo se inventó la imprenta de Gutenberg?", "XV", listOf("XIII", "XVII", "XIX")),
        BankItem("¿En qué isla nació Napoleón Bonaparte?", "Córcega", listOf("Elba", "Cerdeña", "Sicilia")),
        BankItem("¿Qué guerra enfrentó al Norte y al Sur de Estados Unidos entre 1861 y 1865?", "La Guerra de Secesión", listOf("La Guerra de Independencia", "La Guerra de Vietnam", "La Guerra Fría")),
        BankItem("¿Quién fundó el Imperio mongol?", "Gengis Kan", listOf("Atila", "Alejandro Magno", "Tamerlán")),
        BankItem("¿Qué dos monarcas se conocen como los Reyes Católicos?", "Isabel I y Fernando II", listOf("Felipe II e Isabel II", "Carlos I y Juana I", "Alfonso X y Violante")),
        BankItem("¿En qué año comenzó la Primera Guerra Mundial?", "1914", listOf("1904", "1918", "1939")),
        BankItem("¿Qué imperio tuvo a Roma como capital?", "El Imperio romano", listOf("El Imperio otomano", "El Imperio persa", "El Imperio bizantino")),
    )

    val science = listOf(
        BankItem("¿Cuál es la fórmula química del agua?", "H₂O", listOf("CO₂", "NaCl", "O₂")),
        BankItem("¿Qué gas absorben las plantas para realizar la fotosíntesis?", "Dióxido de carbono", listOf("Oxígeno", "Nitrógeno", "Helio")),
        BankItem("¿Qué planeta tiene los anillos más visibles?", "Saturno", listOf("Marte", "Venus", "Mercurio")),
        BankItem("¿Cuál es el hueso más largo del cuerpo humano?", "El fémur", listOf("El húmero", "La tibia", "El peroné")),
        BankItem("¿Cuál es el símbolo químico del oro?", "Au", listOf("Ag", "Or", "Go")),
        BankItem("¿Cuál es el símbolo químico del sodio?", "Na", listOf("K", "Sn", "Sd")),
        BankItem("¿Cuántos planetas tiene el Sistema Solar?", "8", listOf("7", "9", "10")),
        BankItem("¿Cómo se llama la estrella más cercana a la Tierra?", "El Sol", listOf("Sirio", "Próxima Centauri", "La Polar")),
        BankItem("¿En qué unidad se mide la fuerza en el Sistema Internacional?", "Newton", listOf("Vatio", "Julio", "Pascal")),
        BankItem("¿Qué ciencia estudia los seres vivos?", "La biología", listOf("La geología", "La física", "La química")),
        BankItem("¿A qué temperatura hierve el agua a nivel del mar?", "100 °C", listOf("80 °C", "90 °C", "120 °C")),
        BankItem("¿Qué vitamina produce la piel con la luz del sol?", "La vitamina D", listOf("La vitamina C", "La vitamina A", "La vitamina B12")),
        BankItem("¿Cuál es el material natural más duro?", "El diamante", listOf("El cuarzo", "El oro", "El hierro")),
        BankItem("¿Qué capa de la atmósfera filtra gran parte de la radiación ultravioleta?", "La capa de ozono", listOf("La capa de helio", "La capa de metano", "La capa de neón")),
        BankItem("¿Qué partículas de un átomo tienen carga negativa?", "Los electrones", listOf("Los protones", "Los neutrones", "Los fotones")),
        BankItem("¿Cuántos cromosomas tiene una célula humana típica?", "46", listOf("32", "40", "52")),
        BankItem("¿Qué elemento químico tiene el símbolo Fe?", "Hierro", listOf("Flúor", "Francio", "Fósforo")),
        BankItem("¿Qué científico formuló la teoría de la relatividad?", "Albert Einstein", listOf("Isaac Newton", "Galileo Galilei", "Stephen Hawking")),
        BankItem("¿Cuál es el planeta más caliente del Sistema Solar?", "Venus", listOf("Mercurio", "Marte", "Júpiter")),
        BankItem("¿Cuál es el gas más abundante en la atmósfera terrestre?", "El nitrógeno", listOf("El oxígeno", "El dióxido de carbono", "El argón")),
        BankItem("¿Qué órgano filtra la sangre y produce la orina?", "El riñón", listOf("El hígado", "El páncreas", "El bazo")),
        BankItem("¿De qué está compuesto principalmente el Sol?", "Hidrógeno y helio", listOf("Oxígeno y carbono", "Hierro y níquel", "Nitrógeno y argón")),
        BankItem("¿Qué científica ganó premios Nobel de Física y de Química?", "Marie Curie", listOf("Rosalind Franklin", "Ada Lovelace", "Lise Meitner")),
        BankItem("¿Cuál es el órgano más grande del cuerpo humano?", "La piel", listOf("El hígado", "Los pulmones", "El intestino")),
        BankItem("¿Qué planeta tiene la Gran Mancha Roja?", "Júpiter", listOf("Marte", "Saturno", "Neptuno")),
        BankItem("¿Cuántos minutos tarda aproximadamente la luz del Sol en llegar a la Tierra?", "8", listOf("2", "20", "60")),
        BankItem("¿Cuál es el planeta más cercano al Sol?", "Mercurio", listOf("Venus", "Marte", "La Tierra")),
        BankItem("¿Qué planeta se conoce como «el planeta rojo»?", "Marte", listOf("Venus", "Júpiter", "Mercurio")),
    )

    val arts = listOf(
        BankItem("¿Quién escribió «Don Quijote de la Mancha»?", "Miguel de Cervantes", listOf("Lope de Vega", "Francisco de Quevedo", "Calderón de la Barca")),
        BankItem("¿Quién pintó «Las Meninas»?", "Velázquez", listOf("Goya", "Murillo", "El Greco")),
        BankItem("¿Quién pintó la «Mona Lisa»?", "Leonardo da Vinci", listOf("Miguel Ángel", "Rafael", "Botticelli")),
        BankItem("¿Quién escribió «Cien años de soledad»?", "Gabriel García Márquez", listOf("Mario Vargas Llosa", "Julio Cortázar", "Pablo Neruda")),
        BankItem("¿Quién escribió «Romeo y Julieta»?", "William Shakespeare", listOf("Charles Dickens", "Oscar Wilde", "Lord Byron")),
        BankItem("¿Quién pintó «La noche estrellada»?", "Vincent van Gogh", listOf("Claude Monet", "Paul Cézanne", "Salvador Dalí")),
        BankItem("¿Quién pintó el «Guernica»?", "Pablo Picasso", listOf("Salvador Dalí", "Joan Miró", "Francisco de Goya")),
        BankItem("¿Quién compuso «Las cuatro estaciones»?", "Antonio Vivaldi", listOf("Wolfgang Amadeus Mozart", "Johann Sebastian Bach", "Ludwig van Beethoven")),
        BankItem("¿Quién compuso la Novena Sinfonía, con la «Oda a la alegría»?", "Ludwig van Beethoven", listOf("Wolfgang Amadeus Mozart", "Frédéric Chopin", "Joseph Haydn")),
        BankItem("¿Quién escribió «La sombra del viento»?", "Carlos Ruiz Zafón", listOf("Arturo Pérez-Reverte", "Javier Marías", "Eduardo Mendoza")),
        BankItem("¿Quién escribió «Platero y yo»?", "Juan Ramón Jiménez", listOf("Federico García Lorca", "Antonio Machado", "Miguel Hernández")),
        BankItem("¿Quién escribió «Bodas de sangre»?", "Federico García Lorca", listOf("Rafael Alberti", "Miguel de Unamuno", "Gustavo Adolfo Bécquer")),
        BankItem("¿Quién escribió «El principito»?", "Antoine de Saint-Exupéry", listOf("Julio Verne", "Victor Hugo", "Albert Camus")),
        BankItem("¿En qué museo se conserva la «Mona Lisa»?", "El Louvre", listOf("El Prado", "Los Uffizi", "El Museo Británico")),
        BankItem("¿En qué ciudad está el Museo del Prado?", "Madrid", listOf("Barcelona", "Sevilla", "Valencia")),
        BankItem("¿Quién escribió «1984»?", "George Orwell", listOf("Aldous Huxley", "Ray Bradbury", "H. G. Wells")),
        BankItem("¿Quién escribió «Los miserables»?", "Victor Hugo", listOf("Alexandre Dumas", "Honoré de Balzac", "Émile Zola")),
        BankItem("¿Cuántas teclas tiene un piano estándar?", "88", listOf("66", "76", "98")),
        BankItem("¿Quién escribió la saga de «Harry Potter»?", "J. K. Rowling", listOf("J. R. R. Tolkien", "C. S. Lewis", "Roald Dahl")),
        BankItem("¿Qué pintor es famoso por sus relojes blandos?", "Salvador Dalí", listOf("Pablo Picasso", "Joan Miró", "René Magritte")),
        BankItem("¿Quién creó al detective Sherlock Holmes?", "Arthur Conan Doyle", listOf("Agatha Christie", "Edgar Allan Poe", "Charles Dickens")),
        BankItem("¿Quién escribió «Rimas y leyendas»?", "Gustavo Adolfo Bécquer", listOf("Rosalía de Castro", "José de Espronceda", "José Zorrilla")),
        BankItem("¿Quién escribió «La Odisea»?", "Homero", listOf("Virgilio", "Sófocles", "Platón")),
    )

    val language = listOf(
        BankItem("¿Cuál es el plural de «lápiz»?", "Lápices", listOf("Lápizes", "Lápiz", "Lápizs")),
        BankItem("¿Qué palabra está escrita correctamente?", "Excepción", listOf("Exepción", "Escepción", "Excepsión")),
        BankItem("¿Qué palabra lleva la tilde bien puesta?", "Camión", listOf("Cámion", "Camíon", "Cámión")),
        BankItem("¿Cuál es un sinónimo de «rápido»?", "Veloz", listOf("Lento", "Pesado", "Tardío")),
        BankItem("¿Cuál es el antónimo de «generoso»?", "Tacaño", listOf("Amable", "Rico", "Alegre")),
        BankItem("¿Cuántas vocales tiene el abecedario español?", "5", listOf("4", "6", "7")),
        BankItem("¿Cuántas letras tiene el abecedario español actual?", "27", listOf("26", "28", "29")),
        BankItem("¿Qué clase de palabra es «rápidamente»?", "Un adverbio", listOf("Un adjetivo", "Un verbo", "Un sustantivo")),
        BankItem("¿Cuál es el femenino de «actor»?", "Actriz", listOf("Actora", "Actrisa", "Actrís")),
        BankItem("¿Cuál de estas palabras es un palíndromo (se lee igual al revés)?", "Ana", listOf("Casa", "Mesa", "Luna")),
        BankItem("¿Cómo se llama un conjunto de abejas?", "Enjambre", listOf("Rebaño", "Manada", "Bandada")),
        BankItem("¿Cómo se llama un conjunto de ovejas?", "Rebaño", listOf("Enjambre", "Manada", "Bandada")),
        BankItem("¿Cómo se llama un conjunto de peces?", "Banco", listOf("Jauría", "Piara", "Rebaño")),
        BankItem("¿Cuál es el plural de «pez»?", "Peces", listOf("Pezes", "Pez", "Pezs")),
        BankItem("¿Cuál es el sinónimo de «hermoso»?", "Bello", listOf("Feo", "Triste", "Enfadado")),
        BankItem("¿Cuál es el antónimo de «subir»?", "Bajar", listOf("Saltar", "Correr", "Empujar")),
        BankItem("¿Qué signo se escribe al comienzo de una pregunta en español?", "¿", listOf("¡", "«", "¬")),
        BankItem("¿Qué palabra se escribe con h?", "Huevo", listOf("Uevo", "Ueso", "Úmero")),
    )

    val sports = listOf(
        BankItem("¿Cuántos jugadores de un equipo hay a la vez en la pista en baloncesto?", "5", listOf("6", "7", "11")),
        BankItem("¿Cada cuántos años se celebran los Juegos Olímpicos de verano?", "4", listOf("2", "3", "5")),
        BankItem("¿Cuántos puntos vale un triple en baloncesto?", "3", listOf("2", "4", "5")),
        BankItem("¿En qué deporte se puede hacer un «hoyo en uno»?", "Golf", listOf("Tenis", "Esgrima", "Natación")),
        BankItem("¿Qué país organizó el Mundial de fútbol de 2010?", "Sudáfrica", listOf("Brasil", "Alemania", "Rusia")),
        BankItem("¿Qué selección ganó el Mundial de fútbol de 2010?", "España", listOf("Países Bajos", "Alemania", "Uruguay")),
        BankItem("¿Cuántos jugadores de un equipo hay en la pista en voleibol?", "6", listOf("5", "7", "8")),
        BankItem("¿Cuántos aros tiene la bandera olímpica?", "5", listOf("4", "6", "7")),
        BankItem("¿En qué deporte se disputa el Tour de Francia?", "Ciclismo", listOf("Atletismo", "Motociclismo", "Automovilismo")),
        BankItem("¿Qué deporte practica el español Rafael Nadal?", "Tenis", listOf("Golf", "Pádel", "Ciclismo")),
        BankItem("¿De qué país es originario el sumo?", "Japón", listOf("China", "Corea del Sur", "Tailandia")),
        BankItem("¿Cuántos minutos dura un partido de fútbol profesional sin prórroga?", "90", listOf("60", "80", "100")),
        BankItem("¿Cuántos jugadores componen un equipo de fútbol sala en pista?", "5", listOf("6", "7", "11")),
        BankItem("¿Qué deporte se juega en Wimbledon?", "Tenis", listOf("Golf", "Críquet", "Rugby")),
        BankItem("¿En qué deporte se utiliza una red, un balón y se golpea con las manos por encima de ella, con equipos de seis?", "Voleibol", listOf("Balonmano", "Waterpolo", "Baloncesto")),
        BankItem("¿En qué ciudad se celebraron los Juegos Olímpicos de 1992?", "Barcelona", listOf("Madrid", "Sevilla", "Atlanta")),
    )

    val trivia = listOf(
        BankItem("¿Cuántos corazones tiene un pulpo?", "3", listOf("1", "2", "4")),
        BankItem("¿Cuál es el animal terrestre más rápido?", "El guepardo", listOf("El león", "El caballo", "La gacela")),
        BankItem("¿Qué alimento puede conservarse casi indefinidamente sin estropearse?", "La miel", listOf("La leche", "El pan", "Las fresas")),
        BankItem("¿Cuántos huesos tiene el cuerpo de un adulto?", "206", listOf("186", "216", "256")),
        BankItem("¿Cuál es el único mamífero capaz de volar de verdad?", "El murciélago", listOf("La ardilla voladora", "El colibrí", "El pingüino")),
        BankItem("¿Cuál es el animal más grande del mundo?", "La ballena azul", listOf("El elefante africano", "El tiburón ballena", "La jirafa")),
        BankItem("¿De qué color son las cajas negras de los aviones?", "Naranja", listOf("Negro", "Rojo", "Amarillo")),
        BankItem("¿Cuántas patas tiene una araña?", "8", listOf("6", "10", "12")),
        BankItem("¿Cuántas patas tiene un insecto?", "6", listOf("4", "8", "10")),
        BankItem("¿Qué mamífero pone huevos?", "El ornitorrinco", listOf("El canguro", "El delfín", "El koala")),
        BankItem("¿Qué ave puede volar hacia atrás?", "El colibrí", listOf("El gorrión", "La paloma", "La golondrina")),
        BankItem("¿Qué insecto produce la seda que se usa en los tejidos?", "El gusano de seda", listOf("La abeja", "La hormiga", "El escarabajo")),
        BankItem("¿Cuál es el único planeta del Sistema Solar cuyo nombre no procede de un dios?", "La Tierra", listOf("Marte", "Venus", "Saturno")),
        BankItem("¿Qué ave no vuela y vive en la Antártida?", "El pingüino", listOf("El albatros", "La gaviota", "El águila")),
        BankItem("¿Qué animal marino tiene ocho brazos?", "El pulpo", listOf("El calamar", "La medusa", "La estrella de mar")),
        BankItem("¿Qué animal es el más alto del mundo?", "La jirafa", listOf("El elefante", "El avestruz", "El caballo")),
        BankItem("¿Qué animal duerme colgado boca abajo?", "El murciélago", listOf("El loro", "El gato", "El pingüino")),
        BankItem("¿Cuántos meses del año tienen 31 días?", "7", listOf("5", "6", "8")),
        BankItem("¿Cuánto dura aproximadamente un año terrestre?", "365 días y casi 6 horas", listOf("360 días exactos", "12 semanas", "400 días")),
        BankItem("¿Qué parte de la planta absorbe agua del suelo?", "La raíz", listOf("La hoja", "La flor", "El tallo")),
    )

    val logic = listOf(
        BankItem("¿Cuál NO es una fruta?", "Zanahoria", listOf("Manzana", "Pera", "Uva")),
        BankItem("¿Qué día sigue?\nlunes, miércoles, viernes, …", "Domingo", listOf("Sábado", "Lunes", "Martes")),
        BankItem("¿Cuál NO es un planeta?", "La Luna", listOf("Marte", "Venus", "Saturno")),
        BankItem("¿Cuántos huevos hay en media docena?", "6", listOf("4", "8", "12")),
        BankItem("¿Qué número sobra?\n2, 4, 6, 9, 10", "9", listOf("2", "6", "10")),
        BankItem("¿Cuál es el doble de la mitad de 10?", "10", listOf("5", "20", "2")),
        BankItem(
            "Si 3 gatos cazan 3 ratones en 3 minutos, ¿cuántos gatos cazan 100 ratones en 100 minutos?",
            "3", listOf("100", "33", "1"),
        ),
        BankItem("Si ayer fue martes, ¿qué día será mañana?", "Jueves", listOf("Miércoles", "Viernes", "Sábado")),
        BankItem("Pedro es más alto que Luis y Luis es más alto que Ana. ¿Quién es el más bajo?", "Ana", listOf("Pedro", "Luis", "Todos igual")),
        BankItem("¿Cuántos meses del año tienen al menos 28 días?", "Los 12", listOf("Solo 1", "Solo 2", "Solo 6")),
        BankItem("Un granjero tiene 17 ovejas y mueren todas menos 9. ¿Cuántas le quedan?", "9", listOf("8", "17", "0")),
        BankItem("¿Qué número sigue?\n1, 1, 2, 3, 5, 8, …", "13", listOf("11", "12", "15")),
        BankItem("¿Qué ángulo forman las agujas de un reloj a las 3:00?", "90°", listOf("45°", "60°", "180°")),
        BankItem("¿Qué letra sigue?\nA, C, E, G, …", "I", listOf("H", "J", "K")),
        BankItem("¿Qué pesa más: un kilo de plumas o un kilo de hierro?", "Pesan lo mismo", listOf("El hierro", "Las plumas", "Depende del día")),
        BankItem("¿Cuál sobra?\nRojo, Azul, Verde, Triángulo", "Triángulo", listOf("Rojo", "Azul", "Verde")),
        BankItem("¿Cuál sobra?\nMadrid, París, Roma, Nilo", "Nilo", listOf("Madrid", "París", "Roma")),
        BankItem("¿Cuál sobra?\nViolín, Guitarra, Piano, Pincel", "Pincel", listOf("Violín", "Guitarra", "Piano")),
        BankItem("¿Cuál sobra?\nEnero, Martes, Marzo, Abril", "Martes", listOf("Enero", "Marzo", "Abril")),
        BankItem("¿Cuál sobra?\nCuadrado, Círculo, Triángulo, Lunes", "Lunes", listOf("Cuadrado", "Círculo", "Triángulo")),
        BankItem("¿Cuál sobra?\nMano, Pie, Ojo, Zapato", "Zapato", listOf("Mano", "Pie", "Ojo")),
        BankItem("Tiene ciudades pero no casas, montañas pero no árboles y agua pero no peces. ¿Qué es?", "Un mapa", listOf("Un libro", "Un sueño", "Un globo")),
        BankItem("Cuanto más seca, más moja. ¿Qué es?", "La toalla", listOf("La esponja", "El papel", "La lluvia")),
        BankItem("Si lo nombras, desaparece. ¿Qué es?", "El silencio", listOf("El cristal", "La promesa", "El hielo")),
        BankItem("Blanca por dentro, verde por fuera; si quieres que te lo diga, espera. ¿Qué es?", "La pera", listOf("La manzana", "El limón", "El pepino")),
        BankItem("Oro parece, plata no es. ¿Qué es?", "El plátano", listOf("La naranja", "El limón", "El maíz")),
        BankItem("Vuelo sin alas, silbo sin boca, azoto sin manos y nadie me toca. ¿Qué soy?", "El viento", listOf("El trueno", "El pájaro", "La lluvia")),
        BankItem("Tengo 5 manzanas y me como 2. ¿Cuántas manzanas me quedan?", "3", listOf("2", "5", "7")),
        BankItem("¿Cuántas patas tienen 3 perros en total?", "12", listOf("8", "9", "10")),
    )

    /** Banco completo de una categoría (base + ampliación, sin enunciados repetidos). */
    private fun merged(base: List<BankItem>, extra: List<BankItem>): List<BankItem> = (base + extra).distinctBy { it.text }

    private val handWrittenEs: Map<QuestionCategory, List<BankItem>> = mapOf(
        QuestionCategory.GENERAL to merged(general, QuestionBankExtra.general),
        QuestionCategory.GEOGRAPHY to merged(geography, QuestionBankExtra.geography),
        QuestionCategory.HISTORY to merged(history, QuestionBankExtra.history),
        QuestionCategory.SCIENCE to merged(science, QuestionBankExtra.science),
        QuestionCategory.ARTS to merged(arts, QuestionBankExtra.arts),
        QuestionCategory.LANGUAGE to merged(language, QuestionBankExtra.language),
        QuestionCategory.SPORTS to merged(sports, QuestionBankExtra.sports),
        QuestionCategory.TRIVIA to merged(trivia, QuestionBankExtra.trivia),
        QuestionCategory.LOGIC to merged(logic, QuestionBankExtra.logic),
    )

    private val handWrittenEn: Map<QuestionCategory, List<BankItem>> get() = QuestionBankEn.all

    // Banco activo de cada idioma: las preguntas escritas a mano más las generadas que se instalen.
    @Volatile private var activeEs: Map<QuestionCategory, List<BankItem>> = handWrittenEs
    @Volatile private var activeEn: Map<QuestionCategory, List<BankItem>>? = null

    // Bancos de francés, alemán e italiano (cargados de assets). Mientras uno no esté instalado, ese idioma usa el inglés.
    private val activeOther = java.util.concurrent.ConcurrentHashMap<AppLanguage, Map<QuestionCategory, List<BankItem>>>()

    private fun english(): Map<QuestionCategory, List<BankItem>> = activeEn ?: handWrittenEn.also { activeEn = it }

    val allLogic: List<BankItem> get() = byCategory.getValue(QuestionCategory.LOGIC)

    /** Banco activo según el idioma de la app. */
    val byCategory: Map<QuestionCategory, List<BankItem>>
        get() = bankFor(LanguageManager.currentOrDefault())

    /** Banco de un idioma. Si el de francés, alemán o italiano aún no se ha cargado (o está vacío), se usa el inglés. */
    fun bankFor(language: AppLanguage): Map<QuestionCategory, List<BankItem>> = when (language) {
        AppLanguage.ES -> activeEs
        AppLanguage.EN -> english()
        else -> activeOther[language]?.takeIf { it.isNotEmpty() } ?: english()
    }

    /**
     * Añade los bancos cargados de assets en español (sin repetir enunciados ya existentes en ninguna categoría). Cada
     * llamada parte de las preguntas escritas a mano, así que se le pasa todo lo cargado de una vez (ver BankLoader.merge).
     */
    fun install(extra: Map<QuestionCategory, List<BankItem>>) {
        activeEs = combine(handWrittenEs, extra)
    }

    /** Añade el banco generado en inglés. */
    fun installEnglish(extra: Map<QuestionCategory, List<BankItem>>) {
        activeEn = combine(handWrittenEn, extra)
    }

    /** Instala el banco de francés, alemán o italiano (todo viene de assets; no hay preguntas escritas en el código). */
    fun installFor(language: AppLanguage, extra: Map<QuestionCategory, List<BankItem>>) {
        when (language) {
            AppLanguage.ES -> install(extra)
            AppLanguage.EN -> installEnglish(extra)
            else -> activeOther[language] = combine(emptyMap(), extra)
        }
    }

    private fun combine(
        hand: Map<QuestionCategory, List<BankItem>>,
        extra: Map<QuestionCategory, List<BankItem>>,
    ): Map<QuestionCategory, List<BankItem>> {
        val seen = hand.values.flatten().mapTo(HashSet()) { it.text }
        return QuestionCategory.entries.mapNotNull { category ->
            val base = hand[category].orEmpty()
            val added = extra[category].orEmpty().filter { seen.add(it.text) }
            if (base.isEmpty() && added.isEmpty()) null else category to (base + added)
        }.toMap()
    }
}
