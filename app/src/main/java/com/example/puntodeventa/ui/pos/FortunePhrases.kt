package com.example.puntodeventa.ui.pos

/**
 * Fortune-cookie phrases for the end of the client ticket.
 *
 * Keep them kind and light: nothing about politics, religion, illness, death, fear or bad luck.
 * Each one has 17 to 32 characters, so it stays centered on a single line on 58 and 80 mm paper.
 */
object FortunePhrases {

    val all: List<String> = listOf(
        // Sonrisas
        "Tu sonrisa alegra el día",
        "Sonríe, te queda muy bien",
        "Una sonrisa abre puertas",
        "Hoy vas a sonreír mucho",
        "Regala una sonrisa hoy",
        "Tu risa es contagiosa",
        "Reír siempre es buen plan",
        "Tu alegría se nota",
        "Hoy habrá muchas risas",
        "Alguien sonríe gracias a ti",

        // Un buen día
        "Hoy será un gran día",
        "Algo bonito viene en camino",
        "Te espera una linda sorpresa",
        "Lo mejor está por venir",
        "Disfruta las cosas pequeñas",
        "Hoy es un buen día para ti",
        "Cada día trae algo bueno",
        "Una buena noticia te espera",
        "Hoy todo sabe mejor",
        "Mañana también será bonito",
        "Tu semana va a mejorar",
        "Hoy brilla el sol para ti",
        "Un lindo momento se acerca",
        "Guarda este día con cariño",
        "Hoy te mereces algo rico",
        "Vienen días muy bonitos",
        "El día se pone mejor contigo",
        "Pronto tendrás algo que contar",

        // Ánimo
        "Vas por muy buen camino",
        "Tú puedes con todo",
        "Confía en tus ideas",
        "Paso a pasito se llega lejos",
        "Hoy es buen día para empezar",
        "Tus ganas mueven montañas",
        "Lo estás haciendo muy bien",
        "Tu esfuerzo vale la pena",
        "Sueña siempre en grande",
        "Eres más capaz de lo que crees",
        "Una gran idea está por llegar",
        "Cree en ti, vas muy bien",
        "Cada intento te hace mejor",
        "Tu paciencia dará frutos",
        "Hoy puedes lograr algo lindo",
        "Atrévete a probar algo nuevo",
        "Tu talento va a brillar",
        "Un pequeño paso ya es avance",
        "Celebra tus pequeños logros",
        "Tu creatividad no tiene límite",
        "Todo empieza con una idea",
        "Hoy aprenderás algo divertido",
        "Sigue así, vas excelente",
        "Las buenas ideas te buscan",

        // Amabilidad
        "Ser amable siempre suma",
        "Un gracias alegra a cualquiera",
        "Tu amabilidad deja huella",
        "Lo que das con cariño vuelve",
        "Un abrazo mejora todo",
        "Comparte algo rico hoy",
        "Haces del mundo un lugar mejor",
        "Un saludo cambia el día",
        "Tu buen corazón se nota",
        "Las palabras lindas valen oro",
        "Hoy alegrarás a alguien",
        "Di algo bonito a alguien hoy",
        "Ayudar también te hace feliz",
        "Tu buena vibra se contagia",
        "La gente buena te rodea",

        // Amigos y familia
        "Un buen amigo piensa en ti",
        "Llama a quien quieres hoy",
        "La mesa compartida sabe mejor",
        "Un nuevo amigo está cerca",
        "Te quieren más de lo que crees",
        "Los buenos amigos son tesoro",
        "Hoy es día de buena compañía",
        "Una charla bonita te espera",
        "Tu familia te quiere mucho",
        "Un reencuentro lindo se acerca",
        "Invita a alguien a comer",
        "Con amigos todo es mejor",
        "Alguien te recuerda con cariño",
        "Brinda por los buenos ratos",

        // Comida
        "Barriga llena, corazón contento",
        "La vida sabe mejor con salsa",
        "Siempre hay lugar para el postre",
        "Un antojito alegra la tarde",
        "Comer rico es un buen plan",
        "Buen provecho y buena vibra",
        "Hoy te ganaste el postre",
        "Todo mejora con un buen taco",
        "Tu próximo antojo será genial",
        "Un taco a tiempo alegra el día",
        "Qué buen gusto tienes",
        "Elegiste muy bien tu comida",
        "Lo rico se disfruta despacio",
        "El secreto está en la salsa",
        "Hoy tu antojo tenía razón",

        // Calma
        "Respira y disfruta el momento",
        "Date un ratito para ti",
        "Hoy consiéntete un poquito",
        "Sin prisa todo sale mejor",
        "Un paseo te caerá muy bien",
        "Mira el cielo, está bonito",
        "Haz algo que te guste hoy",
        "Descansar también es avanzar",
        "Escucha tu canción favorita",
        "La calma te sienta bien",
        "Una siesta siempre es buena idea",
        "Baila aunque nadie te vea",
        "Hoy toca disfrutar",
        "Lo sencillo también es hermoso",

        // Para ti
        "Eres una persona genial",
        "Qué gusto que existas",
        "Contigo todo es más alegre",
        "Tienes un brillo especial",
        "Eres parte de algo bonito",
        "Tu presencia alegra el lugar",
        "Nunca cambies esa buena vibra",
        "Mereces cosas muy bonitas",
        "Hoy te ves muy bien",
        "Tu buen humor es un regalo",
        "Un viaje divertido te espera",
        "Pronto estrenarás algo lindo",
        "Tu plan favorito se acerca",
        "Vuelve pronto, te esperamos",
        "Gracias por alegrarnos el día"
    )

    /**
     * The phrase for one ticket. Tickets in a row get different ones, the same number changes from
     * one day to the next, and a ticket made again keeps its own.
     */
    fun forTicket(ticketId: String, dateTime: String): String {
        val day = dateTime.substringBefore(' ').hashCode()
        val number = ticketId.toIntOrNull() ?: ticketId.hashCode()
        return all[(day.toLong() + number).mod(all.size)]
    }
}
