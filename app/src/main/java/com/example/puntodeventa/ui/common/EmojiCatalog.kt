package com.example.puntodeventa.ui.common

import com.example.puntodeventa.data.model.Drawing
import java.text.Normalizer

/** One thing to choose, with the words that find it. */
data class EmojiChoice(val emoji: String, val words: String)

data class EmojiGroup(val name: String, val choices: List<EmojiChoice>)

/** "🍕 pizza, 🌮 taco": each emoji followed by its words. */
private fun group(name: String, list: String) = EmojiGroup(
    name,
    list.split(',').map { it.trim() }.filter { it.isNotEmpty() }
        .map { EmojiChoice(it.substringBefore(' '), it.substringAfter(' ', "")) }
)

/** Everything that can be the picture of a product, a category or a menu. (spec 31, Req 3) */
val EMOJI_GROUPS: List<EmojiGroup> = listOf(
    EmojiGroup("Material", Drawing.entries.map { EmojiChoice(it.text, it.words) }),
    group(
        "Construcción y herramienta",
        """🧱 ladrillo tabique muro, 🪨 piedra roca, 🪵 madera leña tronco, 🏗️ obra grúa construcción, 🏠 casa, 🏡 casa jardín,
        🏢 edificio, 🏚️ casa vieja demolición, 🛖 choza, 🚧 obra barrera, 🔨 martillo, ⚒️ martillo pico, 🛠️ herramienta, ⛏️ pico, 🪓 hacha,
        🪚 serrucho sierra, 🔧 llave, 🪛 desarmador, 🔩 tornillo tuerca, 🗜️ prensa, 🪤 trampa, 🧰 caja herramienta, 🪜 escalera,
        🪝 gancho, ⛓️ cadena, 🧲 imán, ⚙️ engrane refacción, 🔗 eslabón cadena, 🪣 cubeta balde, 🖌️ brocha pintura, 🎨 pintura color,
        🚪 puerta, 🪟 ventana vidrio, 🚽 baño taza, 🚿 regadera, 🛁 tina, 🚰 llave agua, 💡 foco luz, 🔌 enchufe luz, 🔋 pila batería,
        ⚡ luz electricidad, 🔦 lámpara, 📏 regla medida, 📐 escuadra, 🦺 chaleco seguridad, 👷 albañil trabajador, ⛑️ casco,
        🧤 guantes, 🥾 botas, ⛰️ montaña arena, 🏖️ arena playa, 🏜️ desierto arena, 💧 agua, 🔥 fuego gas, 🛢️ tambo aceite barril,
        ⛽ gasolina, 📦 caja paquete"""
    ),
    group(
        "Transporte",
        """🚚 camión reparto viaje flete, 🚛 tráiler camión viaje, 🛻 camioneta pickup, 🚜 tractor, 🚗 carro coche, 🚙 camioneta,
        🚐 van, 🚌 autobús, 🚕 taxi, 🏍️ moto, 🛵 moto reparto, 🚲 bicicleta, 🛴 patín, 🛺 mototaxi, 🚑 ambulancia, 🚒 bomberos,
        🚓 patrulla, 🏎️ carreras, 🚂 tren, 🚢 barco, ⛵ velero, 🚤 lancha, ✈️ avión viaje, 🚁 helicóptero, 🚀 cohete, 🛞 llanta,
        🛒 carrito compra, 🅿️ estacionamiento, 🚦 semáforo, 🗺️ mapa, 📍 ubicación, 🧭 brújula"""
    ),
    group(
        "Comida",
        """🌮 taco, 🌯 burrito, 🫔 tamal, 🍕 pizza, 🍔 hamburguesa, 🌭 hot dog jocho, 🍟 papas, 🥪 sándwich torta, 🥙 pita gringa, 🧆 falafel,
        🍗 pollo, 🍖 costilla carne, 🥩 carne bistec, 🥓 tocino, 🍤 camarón, 🍣 sushi, 🍱 bento comida, 🍙 arroz, 🍚 arroz, 🍛 curry guisado,
        🍜 sopa ramen, 🍝 espagueti pasta, 🍲 caldo pozole, 🥘 cazuela paella, 🫕 fondue queso, 🥣 cereal avena, 🥗 ensalada, 🍳 huevo desayuno,
        🥚 huevo, 🧀 queso, 🧈 mantequilla, 🍞 pan, 🥖 baguette bolillo, 🥐 cuerno, 🥨 pretzel, 🥯 bagel, 🫓 tortilla gordita, 🥞 hot cakes, 🧇 waffle,
        🍿 palomitas, 🥫 lata, 🧂 sal, 🥟 empanada, 🥠 galleta, 🥡 para llevar, 🍢 brocheta, 🍥 pescado, 🍽️ plato comida, 🍴 cubiertos, 🥄 cuchara, 🔪 cuchillo"""
    ),
    group(
        "Fruta y verdura",
        """🍎 manzana, 🍏 manzana verde, 🍐 pera, 🍊 naranja, 🍋 limón, 🍌 plátano, 🍉 sandía, 🍇 uva, 🍓 fresa, 🫐 mora, 🍈 melón,
        🍒 cereza, 🍑 durazno, 🥭 mango, 🍍 piña, 🥥 coco, 🥝 kiwi, 🍅 jitomate tomate, 🫒 aceituna, 🥑 aguacate, 🍆 berenjena, 🥔 papa,
        🥕 zanahoria, 🌽 elote maíz, 🌶️ chile picante, 🫑 pimiento, 🥒 pepino, 🥬 lechuga, 🥦 brócoli, 🧄 ajo, 🧅 cebolla, 🍄 hongo champiñón,
        🥜 cacahuate, 🫘 frijol, 🌰 castaña nuez"""
    ),
    group(
        "Postres",
        """🍦 helado, 🍧 raspado nieve, 🍨 helado, 🍩 dona, 🍪 galleta, 🎂 pastel cumpleaños, 🍰 pastel, 🧁 panquecito cupcake, 🥧 pay,
        🍫 chocolate, 🍬 dulce, 🍭 paleta, 🍮 flan, 🍯 miel, 🥮 pan"""
    ),
    group(
        "Bebidas",
        """🥤 refresco soda, 🧃 jugo, 🧋 té boba, ☕ café, 🍵 té, 🫖 tetera, 🥛 leche, 🍼 biberón leche, 🧉 mate, 🧊 hielo, 🍺 cerveza,
        🍻 cervezas, 🥂 brindis, 🍷 vino, 🥃 whisky tequila, 🍸 cóctel, 🍹 cóctel bebida, 🍾 champaña, 🍶 sake botella"""
    ),
    group(
        "Tienda y casa",
        """🛍️ bolsa compras, 🎁 regalo, 🏪 tienda, 🏬 almacén, 🏭 fábrica, 🏷️ etiqueta precio, 💵 dinero billete, 💰 dinero, 💳 tarjeta, 🧾 ticket recibo,
        🛋️ sillón mueble, 🪑 silla, 🛏️ cama, 🪞 espejo, 🖼️ cuadro, 🕯️ vela, 🧹 escoba, 🧺 canasta, 🧻 papel, 🧼 jabón, 🧽 esponja, 🧴 shampoo crema,
        🪒 rastrillo, 🪥 cepillo, 🗑️ basura, 🔑 llave, 🔒 candado, 🧯 extintor, 🧸 juguete oso, 🪴 maceta, 🏺 jarrón barro, 🧵 hilo, 🪡 aguja, 🧶 estambre,
        ✂️ tijeras, 📌 chincheta, 📎 clip, ✏️ lápiz, 🖊️ pluma, 📒 cuaderno, 📚 libros, 🎒 mochila, 💊 medicina, 🩹 curita, 🩺 doctor, 🌡️ termómetro, 🧪 químico laboratorio"""
    ),
    group(
        "Ropa",
        """👕 playera, 👔 camisa, 👖 pantalón, 🩳 short, 👗 vestido, 👚 blusa, 🧥 chamarra abrigo, 🧦 calcetines, 👟 tenis, 👞 zapato, 👠 tacón,
        👡 sandalia, 👢 bota, 🩴 chancla, 👜 bolsa, 👛 monedero, 💼 portafolio, 🧢 gorra, 👒 sombrero, 🎩 sombrero, 👑 corona, 👓 lentes, 🕶️ lentes sol,
        ⌚ reloj, 💍 anillo joya, 💎 diamante joya, 💄 labial maquillaje, 💅 uñas, 💇 cabello corte, 💈 barbería"""
    ),
    group(
        "Aparatos",
        """📱 celular teléfono, ☎️ teléfono, 💻 computadora, 🖥️ pantalla computadora, 🖨️ impresora, ⌨️ teclado, 🖱️ ratón, 📷 cámara, 🎥 video, 📺 televisión,
        📻 radio, 🎧 audífonos, 🎤 micrófono, 🔊 bocina, ⏰ despertador, 🎮 videojuego, 💾 memoria, 📡 antena, 🔭 telescopio, 🔬 microscopio"""
    ),
    group(
        "Animales",
        """🐶 perro, 🐱 gato, 🐭 ratón, 🐹 hámster, 🐰 conejo, 🦊 zorro, 🐻 oso, 🐼 panda, 🐨 koala, 🐯 tigre, 🦁 león, 🐮 vaca res, 🐷 cerdo puerco,
        🐸 rana, 🐵 mono, 🐔 gallina pollo, 🐓 gallo, 🐧 pingüino, 🐦 pájaro, 🐤 pollito, 🦆 pato, 🦅 águila, 🦉 búho, 🐺 lobo, 🐗 jabalí, 🐴 caballo, 🦄 unicornio,
        🐝 abeja, 🦋 mariposa, 🐌 caracol, 🐞 catarina, 🐢 tortuga, 🐍 serpiente, 🦎 lagartija, 🐙 pulpo, 🦐 camarón, 🦀 cangrejo, 🐟 pescado, 🐬 delfín, 🐳 ballena,
        🦈 tiburón, 🐊 cocodrilo, 🐘 elefante, 🐪 camello, 🦒 jirafa, 🐂 toro, 🐄 vaca, 🐖 cerdo, 🐑 borrego, 🐐 chivo, 🦌 venado, 🦃 guajolote pavo, 🦜 perico, 🐾 huella mascota, 🦴 hueso"""
    ),
    group(
        "Plantas y clima",
        """🌱 planta semilla, 🌿 hierba, 🍀 trébol, 🍃 hoja, 🍂 otoño, 🌵 cactus nopal, 🌴 palmera, 🌳 árbol, 🌲 pino, 🌾 trigo, 💐 ramo flores, 🌹 rosa, 🌷 tulipán,
        🌻 girasol, 🌸 flor, 🌺 flor, 🌼 flor, ☀️ sol, 🌙 luna, ⭐ estrella, 🌟 estrella, ☁️ nube, 🌧️ lluvia, ⛈️ tormenta, ❄️ nieve frío, 🌈 arcoíris, 🌊 mar ola, 🌋 volcán, 🌍 mundo planeta"""
    ),
    group(
        "Fiesta y deporte",
        """🎉 fiesta, 🎊 fiesta, 🎈 globo, 🎀 moño, 🪅 piñata, 🎄 navidad, 🎃 halloween, 🎆 cohetes, 🏆 trofeo premio, 🥇 medalla, 🎯 diana, 🎲 dado juego, 🧩 rompecabezas,
        🎸 guitarra, 🎺 trompeta, 🥁 tambor, 🎹 piano, 🎵 música, 🎬 cine, 🎟️ boleto, ⚽ futbol, 🏀 basquetbol, 🏈 americano, ⚾ beisbol, 🎾 tenis, 🏐 voleibol,
        🥊 box, 🏋️ gimnasio pesas, 🏊 nadar alberca, 🎣 pescar, 🎳 boliche, ⛺ campamento"""
    ),
    group(
        "Caras y gente",
        """😀 feliz, 😊 sonrisa, 🥰 amor, 😍 amor, 😎 genial lentes, 🤩 estrella, 😋 rico, 😏 pícaro, 🤔 pensando, 😂 risa, 😴 sueño, 🤠 vaquero, 🥳 fiesta, 🤖 robot, 👻 fantasma, 💀 calavera,
        👶 bebé, 👦 niño, 👧 niña, 👨 hombre, 👩 mujer, 👴 abuelo, 👵 abuela, 👨‍🍳 cocinero, 👩‍🍳 cocinera, 👨‍🔧 mecánico, 👨‍🌾 campesino, 💪 fuerte, 👍 bien, 👏 aplauso, 🙏 gracias, 🤝 trato"""
    ),
    group(
        "Señales",
        """❤️ corazón rojo, 🧡 corazón naranja, 💛 corazón amarillo, 💚 corazón verde, 💙 corazón azul, 💜 corazón morado, 🖤 corazón negro, 🔴 rojo, 🟠 naranja, 🟡 amarillo, 🟢 verde,
        🔵 azul, 🟣 morado, ⚫ negro, ⚪ blanco, 🟤 café, 🟥 rojo, 🟧 naranja, 🟨 amarillo, 🟩 verde, 🟦 azul, ⬛ negro, ⬜ blanco, ✅ listo, ❌ no, ❗ importante, ❓ duda, ⚠️ cuidado,
        🚫 prohibido, ♻️ reciclar, 💯 cien, 🆕 nuevo, 🔔 campana aviso, 📢 anuncio, 1️⃣ uno, 2️⃣ dos, 3️⃣ tres, 4️⃣ cuatro, 5️⃣ cinco, 🔟 diez, 🇲🇽 méxico bandera, 🇺🇸 estados unidos bandera"""
    )
)

private fun plain(text: String) =
    Normalizer.normalize(text.lowercase(), Normalizer.Form.NFD).replace(Regex("\\p{Mn}+"), "")

/** The groups with what matches every word of [query]; a group's own name brings all of it. (Req 3.3) */
internal fun searchEmojis(query: String, groups: List<EmojiGroup> = EMOJI_GROUPS): List<EmojiGroup> {
    val words = plain(query).split(' ').filter { it.isNotBlank() }
    if (words.isEmpty()) return groups
    return groups.mapNotNull { group ->
        val name = plain(group.name)
        val found = group.choices.filter { choice ->
            val own = "$name ${plain(choice.words)}".split(' ')
            words.all { word -> own.any { it.startsWith(word) } }
        }
        if (found.isEmpty()) null else group.copy(choices = found)
    }
}
