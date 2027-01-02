package com.boristream.app.datos

import android.content.Context
import androidx.paging.PagingSource
import androidx.room.*
import kotlinx.coroutines.flow.Flow

object Tipo {
    const val VIVO = "vivo"
    const val PELI = "peli"
    const val SERIE = "serie"
    const val EPISODIO = "episodio"
}

/** [secreto] es la dirección, usuario y clave cifrados con el Keystore de Android. */
@Entity
data class Cuenta(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val nombre: String,
    val xtream: Boolean,
    val secreto: String,
    val sincronizada: Long = 0,
    val vence: Long = 0,
    /** Título de la tarjeta: país o tema. */
    @ColumnInfo(defaultValue = "") val region: String = "",
    /** Vacío si la añadió la persona; si no, de dónde vino el servidor integrado. */
    @ColumnInfo(defaultValue = "") val origen: String = "",
    @ColumnInfo(defaultValue = "0") val orden: Int = 0,
    /** Cambios de categorías que mandó el panel, en JSON. */
    @ColumnInfo(defaultValue = "") val cats: String = "",
)

@Entity(primaryKeys = ["cuenta", "tipo", "cat"])
data class Categoria(
    val cuenta: Long, val tipo: String, val cat: String,
    val nombre: String, val orden: Int, val bloqueada: Boolean,
    /** Lo que se cambió en el panel; el nombre y el orden originales se conservan para poder deshacerlo. */
    @ColumnInfo(defaultValue = "0") val oculta: Boolean = false,
    @ColumnInfo(defaultValue = "") val alias: String = "",
    @ColumnInfo(defaultValue = "1000000") val lugar: Int = 1_000_000,
    /** Va en la sección Deportes en vez de en la suya. */
    @ColumnInfo(defaultValue = "0") val deporte: Boolean = false,
    /** Id de la sección propia a la que se movió en el panel. */
    @ColumnInfo(defaultValue = "") val seccion: String = "",
    /** Sale en los perfiles de niños. */
    @ColumnInfo(defaultValue = "0") val nino: Boolean = false,
) {
    val titulo: String get() = alias.ifEmpty { nombre }
}

/** Lo que el usuario bloqueó o desbloqueó a mano; sobrevive a las sincronizaciones. Con [NINOS] delante del tipo, lo que marcó para niños. */
@Entity(primaryKeys = ["cuenta", "tipo", "cat"])
data class Bloqueo(val cuenta: Long, val tipo: String, val cat: String, val bloqueada: Boolean)

@Entity(indices = [Index("cuenta", "tipo", "ext", unique = true), Index("cuenta", "tipo", "cat", "orden"), Index("cuenta", "tipo", "deporte")])
data class Item(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val cuenta: Long, val tipo: String, val ext: String,
    val nombre: String, val logo: String, val cat: String,
    val orden: Int,
    val url: String = "", val formato: String = "", val nota: String = "", val agregado: Long = 0,
    /** Clave de [Deportes.tipos]; vacío si no es deportivo. */
    @ColumnInfo(defaultValue = "") val deporte: String = "",
)

/** Episodios de listas M3U. En Xtream se piden al abrir la serie. */
@Entity(indices = [Index("cuenta", "serie")])
data class Episodio(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val cuenta: Long, val serie: String, val ext: String,
    val temporada: Int, val numero: Int, val nombre: String,
    val url: String = "", val formato: String = "",
)

@Entity(primaryKeys = ["cuenta", "tipo", "ext"])
data class Favorito(val cuenta: Long, val tipo: String, val ext: String, val fecha: Long)

@Entity(primaryKeys = ["cuenta", "tipo", "ext"])
data class Progreso(
    val cuenta: Long, val tipo: String, val ext: String,
    val nombre: String, val logo: String, val cat: String,
    val serie: String, val posicion: Long, val duracion: Long, val fecha: Long,
)

/** Perfil en uso: una sola fila. Con [ninos] solo se ven las categorías marcadas para ellos. */
@Entity
data class Modo(@PrimaryKey val id: Int = 1, val perfil: String, val ninos: Boolean)

// Favorito y Progreso son siempre los del perfil en uso; lo de los demás perfiles espera aquí.
@Entity(primaryKeys = ["perfil", "cuenta", "tipo", "ext"])
data class FavoritoPerfil(val perfil: String, val cuenta: Long, val tipo: String, val ext: String, val fecha: Long)
@Entity(primaryKeys = ["perfil", "cuenta", "tipo", "ext"])
data class ProgresoPerfil(
    val perfil: String, val cuenta: Long, val tipo: String, val ext: String,
    val nombre: String, val logo: String, val cat: String,
    val serie: String, val posicion: Long, val duracion: Long, val fecha: Long,
)

/** Prefijo del tipo en [Bloqueo] para lo marcado a mano como de niños. */
const val NINOS = "n:"

data class ConteoDeporte(val tipo: String, val deporte: String, val total: Int)
data class Trozo(val cuenta: Long, val tipo: String, val cat: String, val titulo: String, val total: Int)
data class PorPais(val codigo: String, val total: Int)
data class Conteo(val tipo: String, val total: Int)
data class Total(val cuenta: Long, val tipo: String, val total: Int)

/** Ni escondido desde el panel, ni bloqueado por el control parental (salvo que se haya escrito el PIN). */
private const val VISIBLE = """NOT EXISTS(SELECT 1 FROM Categoria c WHERE c.cuenta=i.cuenta
    AND c.tipo=i.tipo AND c.cat=i.cat AND (c.oculta OR (c.bloqueada AND NOT :todo)))
    AND (NOT EXISTS(SELECT 1 FROM Modo WHERE ninos) OR EXISTS(SELECT 1 FROM Categoria k WHERE k.cuenta=i.cuenta AND k.tipo=i.tipo AND k.cat=i.cat AND k.nino))"""

/** Lo que se movió a Deportes o a una sección propia no se repite en la suya. */
private const val SUELTO = "AND NOT EXISTS(SELECT 1 FROM Categoria d WHERE d.cuenta=i.cuenta AND d.tipo=i.tipo AND d.cat=i.cat AND (d.deporte OR d.seccion!=''))"

@Dao
interface Datos {
    @Query("SELECT * FROM Cuenta ORDER BY orden, id") fun cuentas(): Flow<List<Cuenta>>
    @Query("SELECT * FROM Cuenta WHERE id=:id") suspend fun cuenta(id: Long): Cuenta?
    @Query("SELECT * FROM Cuenta WHERE origen LIKE :tipo||':%'") suspend fun integradas(tipo: String): List<Cuenta>
    @Query("UPDATE Cuenta SET nombre=:nombre, region=:region, orden=:orden WHERE id=:id") suspend fun retocar(id: Long, nombre: String, region: String, orden: Int)
    @Query("UPDATE Cuenta SET secreto=:secreto, xtream=:xtream, sincronizada=0 WHERE id=:id") suspend fun cambiarAcceso(id: Long, secreto: String, xtream: Boolean)
    @Insert suspend fun guardar(c: Cuenta): Long
    @Query("UPDATE Cuenta SET sincronizada=:fecha, vence=:vence WHERE id=:id") suspend fun marcar(id: Long, fecha: Long, vence: Long)

    @Query("SELECT * FROM Categoria WHERE cuenta=:cuenta AND tipo=:tipo AND NOT oculta AND (NOT EXISTS(SELECT 1 FROM Modo WHERE ninos) OR nino) ORDER BY lugar, orden") fun categorias(cuenta: Long, tipo: String): Flow<List<Categoria>>
    @Query("SELECT * FROM Categoria WHERE cuenta=:cuenta ORDER BY tipo, orden") suspend fun todasLasCategorias(cuenta: Long): List<Categoria>
    @Update suspend fun cambiarCategorias(l: List<Categoria>)
    @Query("UPDATE Cuenta SET cats=:cats WHERE id=:id") suspend fun ponerCats(id: Long, cats: String)
    @Insert(onConflict = OnConflictStrategy.IGNORE) suspend fun ponerCategorias(l: List<Categoria>)
    @Insert(onConflict = OnConflictStrategy.IGNORE) suspend fun ponerItems(l: List<Item>)
    @Insert suspend fun ponerEpisodios(l: List<Episodio>)

    @Query("SELECT * FROM Bloqueo WHERE cuenta=:cuenta") suspend fun bloqueos(cuenta: Long): List<Bloqueo>
    @Insert(onConflict = OnConflictStrategy.REPLACE) suspend fun ponerBloqueo(b: Bloqueo)
    @Query("UPDATE Categoria SET bloqueada=:si WHERE cuenta=:cuenta AND tipo=:tipo AND cat=:cat") suspend fun bloquearCat(cuenta: Long, tipo: String, cat: String, si: Boolean)
    @Transaction suspend fun bloquear(b: Bloqueo) { ponerBloqueo(b); bloquearCat(b.cuenta, b.tipo, b.cat, b.bloqueada) }

    @Query("SELECT i.* FROM Item i WHERE cuenta=:cuenta AND tipo=:tipo AND $VISIBLE $SUELTO ORDER BY orden")
    fun todos(cuenta: Long, tipo: String, todo: Boolean): PagingSource<Int, Item>
    @Query("SELECT i.* FROM Item i WHERE cuenta=:cuenta AND tipo=:tipo AND cat=:cat AND $VISIBLE ORDER BY orden")
    fun deCategoria(cuenta: Long, tipo: String, cat: String, todo: Boolean): PagingSource<Int, Item>
    @Query("SELECT i.* FROM Item i JOIN Favorito f ON f.cuenta=i.cuenta AND f.tipo=i.tipo AND f.ext=i.ext WHERE i.cuenta=:cuenta AND i.tipo=:tipo AND $VISIBLE ORDER BY f.fecha DESC")
    fun favoritos(cuenta: Long, tipo: String, todo: Boolean): Flow<List<Item>>
    @Query("SELECT i.* FROM Item i WHERE cuenta=:cuenta AND tipo=:tipo AND nombre LIKE '%'||:texto||'%' ESCAPE '\\' AND $VISIBLE ORDER BY LENGTH(nombre), orden LIMIT 60")
    suspend fun buscar(cuenta: Long, tipo: String, texto: String, todo: Boolean): List<Item>
    @Query("SELECT i.* FROM Item i WHERE cuenta=:cuenta AND tipo=:tipo AND $VISIBLE $SUELTO ORDER BY agregado DESC, orden LIMIT 30")
    fun recientes(cuenta: Long, tipo: String, todo: Boolean): Flow<List<Item>>
    @Query("SELECT i.* FROM Item i WHERE cuenta=:cuenta AND tipo='vivo' AND cat=:cat ORDER BY orden LIMIT 3000")
    suspend fun canales(cuenta: Long, cat: String): List<Item>
    @Query("SELECT i.* FROM Item i WHERE cuenta=:cuenta AND tipo=:tipo AND deporte!='' AND (:cual='' OR deporte=:cual) AND $VISIBLE ORDER BY orden")
    fun deportes(cuenta: Long, tipo: String, cual: String, todo: Boolean): PagingSource<Int, Item>
    @Query("SELECT i.* FROM Item i WHERE cuenta=:cuenta AND tipo='vivo' AND deporte!='' AND $VISIBLE ORDER BY orden LIMIT 30")
    fun primerosDeportes(cuenta: Long, todo: Boolean): Flow<List<Item>>
    @Query("SELECT tipo, deporte, COUNT(*) total FROM Item i WHERE cuenta=:cuenta AND tipo IN ('vivo','peli') AND deporte!='' AND $VISIBLE GROUP BY tipo, deporte")
    fun conteoDeportes(cuenta: Long, todo: Boolean): Flow<List<ConteoDeporte>>
    // El prefijo del nombre ("PR | …") o la categoría dicen el país.
    @Query("""SELECT UPPER(SUBSTR(nombre,1,2)) codigo, COUNT(*) total FROM Item i WHERE cuenta=:cuenta AND tipo='vivo'
        AND (nombre LIKE '__|%' OR nombre LIKE '__ |%' OR nombre LIKE '__:%' OR nombre LIKE '__ :%') AND $VISIBLE GROUP BY 1""")
    fun paises(cuenta: Long, todo: Boolean): Flow<List<PorPais>>
    @Query("""SELECT i.* FROM Item i WHERE cuenta=:cuenta AND tipo='vivo' AND (nombre LIKE :codigo||'|%' OR nombre LIKE :codigo||' |%'
        OR nombre LIKE :codigo||':%' OR nombre LIKE :codigo||' :%' OR cat IN (:cats)) AND $VISIBLE ORDER BY orden""")
    fun dePais(cuenta: Long, codigo: String, cats: List<String>, todo: Boolean): PagingSource<Int, Item>
    @Query("""SELECT i.* FROM Item i JOIN (SELECT CASE tipo WHEN 'episodio' THEN serie ELSE ext END e, MAX(fecha) f FROM Progreso
        WHERE cuenta=:cuenta AND tipo=:origen GROUP BY 1) p ON p.e=i.ext WHERE i.cuenta=:cuenta AND i.tipo=:tipo AND $VISIBLE ORDER BY p.f DESC LIMIT 20""")
    fun vistos(cuenta: Long, tipo: String, origen: String, todo: Boolean): Flow<List<Item>>
    @Query("""SELECT i.* FROM Item i WHERE cuenta=:cuenta AND tipo=:tipo AND CAST(nota AS REAL) BETWEEN 1 AND 9.8 AND logo!='' AND $VISIBLE $SUELTO
        ORDER BY CAST(nota AS REAL) DESC, agregado DESC LIMIT 10""")
    suspend fun valoradas(cuenta: Long, tipo: String, todo: Boolean): List<Item>
    @Query("SELECT i.* FROM Item i WHERE cuenta=:cuenta AND tipo=:tipo AND cat=:cat AND $VISIBLE ORDER BY agregado DESC, orden LIMIT 20")
    suspend fun primeros(cuenta: Long, tipo: String, cat: String, todo: Boolean): List<Item>
    // Las secciones propias juntan todos los servidores; primero el que está en uso.
    @Query("""SELECT c.cuenta, c.tipo, c.cat, CASE c.alias WHEN '' THEN c.nombre ELSE c.alias END titulo, COUNT(*) total FROM Categoria c JOIN Item i ON i.cuenta=c.cuenta AND i.tipo=c.tipo AND i.cat=c.cat
        WHERE c.seccion=:seccion AND c.cuenta>0 AND NOT c.oculta AND (c.nino OR NOT EXISTS(SELECT 1 FROM Modo WHERE ninos)) AND (:todo OR NOT c.bloqueada)
        GROUP BY c.cuenta, c.tipo, c.cat ORDER BY c.cuenta=:activa DESC, c.cuenta, c.lugar, c.orden""")
    fun trozos(seccion: String, activa: Long, todo: Boolean): Flow<List<Trozo>>
    @Query("""SELECT i.* FROM Categoria c JOIN Item i ON i.cuenta=c.cuenta AND i.tipo=c.tipo AND i.cat=c.cat
        WHERE c.seccion=:seccion AND c.cuenta>0 AND NOT c.oculta AND (c.nino OR NOT EXISTS(SELECT 1 FROM Modo WHERE ninos)) AND (:todo OR NOT c.bloqueada) AND c.tipo=:tipo
        AND (:cuenta=0 OR (c.cuenta=:cuenta AND c.cat=:cat)) ORDER BY c.cuenta=:activa DESC, c.cuenta, c.lugar, c.orden, i.orden""")
    fun deSeccion(seccion: String, tipo: String, cuenta: Long, cat: String, activa: Long, todo: Boolean): PagingSource<Int, Item>
    @Query("SELECT * FROM Item WHERE cuenta=:cuenta AND tipo=:tipo AND cat=:cat") suspend fun itemsDe(cuenta: Long, tipo: String, cat: String): List<Item>
    @Query("SELECT id, nombre, logo, nota FROM Item i WHERE cuenta=:cuenta AND tipo=:tipo AND $VISIBLE ORDER BY orden") suspend fun titulos(cuenta: Long, tipo: String, todo: Boolean): List<Peli>
    @Query("SELECT id, nombre, logo, nota FROM Item i WHERE cuenta=:cuenta AND tipo='peli' AND $VISIBLE ORDER BY orden") suspend fun pelis(cuenta: Long, todo: Boolean): List<Peli>
    /** Avisa cuando se esconde o se bloquea una categoría. */
    @Query("SELECT COUNT(*)*1000 + SUM(oculta) + SUM(bloqueada) + 7*SUM(nino) + (SELECT COUNT(*)*500 FROM Modo WHERE ninos) FROM Categoria WHERE tipo='peli' AND cuenta>0") fun cambiosPelis(): Flow<Long?>
    @Query("SELECT * FROM Item WHERE id IN (:ids)") suspend fun porIds(ids: List<Long>): List<Item>
    @Update suspend fun cambiarItems(l: List<Item>)
    @Query("SELECT * FROM Item WHERE cuenta=:cuenta AND tipo=:tipo AND ext=:ext") suspend fun item(cuenta: Long, tipo: String, ext: String): Item?
    @Query("SELECT * FROM Episodio WHERE cuenta=:cuenta AND serie=:serie ORDER BY temporada, numero") suspend fun episodios(cuenta: Long, serie: String): List<Episodio>
    @Query("SELECT cuenta, tipo, COUNT(*) total FROM Item i WHERE cuenta>0 AND NOT EXISTS(SELECT 1 FROM Categoria c WHERE c.cuenta=i.cuenta AND c.tipo=i.tipo AND c.cat=i.cat AND c.oculta) GROUP BY cuenta, tipo") fun totales(): Flow<List<Total>>
    @Query("SELECT i.* FROM Item i WHERE cuenta>0 AND cuenta!=:cuenta AND tipo='vivo' AND nombre LIKE '%'||:palabra||'%' AND nombre LIKE '%'||:otra||'%' AND $VISIBLE LIMIT 5000")
    suspend fun canalesParecidos(cuenta: Long, palabra: String, otra: String, todo: Boolean): List<Item>
    @Query("SELECT tipo, COUNT(*) total FROM Item i WHERE cuenta=:cuenta AND NOT EXISTS(SELECT 1 FROM Categoria c WHERE c.cuenta=i.cuenta AND c.tipo=i.tipo AND c.cat=i.cat AND (c.oculta OR (NOT c.nino AND EXISTS(SELECT 1 FROM Modo WHERE ninos)))) GROUP BY tipo") fun conteos(cuenta: Long): Flow<List<Conteo>>

    @Query("SELECT EXISTS(SELECT 1 FROM Favorito WHERE cuenta=:cuenta AND tipo=:tipo AND ext=:ext)") fun esFavorito(cuenta: Long, tipo: String, ext: String): Flow<Boolean>
    @Query("SELECT EXISTS(SELECT 1 FROM Favorito WHERE cuenta=:cuenta AND tipo=:tipo AND ext=:ext)") suspend fun hayFavorito(cuenta: Long, tipo: String, ext: String): Boolean
    @Insert(onConflict = OnConflictStrategy.REPLACE) suspend fun ponerFavorito(f: Favorito)
    @Query("DELETE FROM Favorito WHERE cuenta=:cuenta AND tipo=:tipo AND ext=:ext") suspend fun quitarFavorito(cuenta: Long, tipo: String, ext: String)

    @Insert(onConflict = OnConflictStrategy.REPLACE) suspend fun ponerProgreso(p: Progreso)
    @Query("SELECT * FROM Progreso WHERE cuenta=:cuenta AND tipo=:tipo AND ext=:ext") suspend fun progreso(cuenta: Long, tipo: String, ext: String): Progreso?
    @Query("SELECT * FROM Progreso WHERE cuenta=:cuenta AND serie=:serie") fun progresoSerie(cuenta: Long, serie: String): Flow<List<Progreso>>
    @Query("DELETE FROM Progreso WHERE cuenta=:cuenta AND tipo=:tipo AND ext=:ext") suspend fun quitarProgreso(cuenta: Long, tipo: String, ext: String)
    @Query("DELETE FROM Progreso WHERE cuenta=:cuenta") suspend fun borrarHistorial(cuenta: Long)
    @Query("""SELECT * FROM Progreso p WHERE cuenta=:cuenta AND tipo!='vivo' AND (NOT EXISTS(SELECT 1 FROM Categoria c
        WHERE c.cuenta=p.cuenta AND c.cat=p.cat AND (c.oculta OR (c.bloqueada AND NOT :todo)) AND c.tipo=CASE p.tipo WHEN 'episodio' THEN 'serie' ELSE p.tipo END))
        ORDER BY fecha DESC LIMIT 40""")
    fun seguirViendo(cuenta: Long, todo: Boolean): Flow<List<Progreso>>
    @Query("SELECT i.* FROM Item i JOIN Progreso p ON p.cuenta=i.cuenta AND p.tipo=i.tipo AND p.ext=i.ext WHERE i.cuenta=:cuenta AND i.tipo='vivo' AND $VISIBLE ORDER BY p.fecha DESC LIMIT 20")
    fun ultimosCanales(cuenta: Long, todo: Boolean): Flow<List<Item>>

    // ---- perfiles ----
    @Query("SELECT * FROM Modo WHERE id=1") fun modo(): Flow<Modo?>
    @Query("SELECT * FROM Modo WHERE id=1") suspend fun modoActual(): Modo?
    @Insert(onConflict = OnConflictStrategy.REPLACE) suspend fun ponerModo(m: Modo)
    @Query("INSERT OR REPLACE INTO FavoritoPerfil (perfil, cuenta, tipo, ext, fecha) SELECT :p, cuenta, tipo, ext, fecha FROM Favorito") suspend fun apartarFavoritos(p: String)
    @Query("INSERT OR REPLACE INTO Favorito (cuenta, tipo, ext, fecha) SELECT cuenta, tipo, ext, fecha FROM FavoritoPerfil WHERE perfil=:p") suspend fun traerFavoritos(p: String)
    @Query("INSERT OR REPLACE INTO ProgresoPerfil (perfil, cuenta, tipo, ext, nombre, logo, cat, serie, posicion, duracion, fecha) SELECT :p, cuenta, tipo, ext, nombre, logo, cat, serie, posicion, duracion, fecha FROM Progreso") suspend fun apartarProgreso(p: String)
    @Query("INSERT OR REPLACE INTO Progreso (cuenta, tipo, ext, nombre, logo, cat, serie, posicion, duracion, fecha) SELECT cuenta, tipo, ext, nombre, logo, cat, serie, posicion, duracion, fecha FROM ProgresoPerfil WHERE perfil=:p") suspend fun traerProgreso(p: String)
    @Query("DELETE FROM Favorito") suspend fun quitarFavoritos()
    @Query("DELETE FROM Progreso") suspend fun quitarProgresos()
    @Query("DELETE FROM FavoritoPerfil WHERE perfil=:p") suspend fun olvidarFavoritos(p: String)
    @Query("DELETE FROM ProgresoPerfil WHERE perfil=:p") suspend fun olvidarProgreso(p: String)
    @Query("DELETE FROM FavoritoPerfil WHERE cuenta=:c") suspend fun olvidarFavoritosDe(c: Long)
    @Query("DELETE FROM ProgresoPerfil WHERE cuenta=:c") suspend fun olvidarProgresoDe(c: Long)
    /** Guarda lo del perfil que sale y trae lo del que entra, todo o nada. */
    @Transaction suspend fun cambiarPerfil(a: String, ninos: Boolean) {
        val de = modoActual()?.perfil.orEmpty()
        if (de != a) {
            olvidarFavoritos(de); olvidarProgreso(de); apartarFavoritos(de); apartarProgreso(de)
            quitarFavoritos(); quitarProgresos(); traerFavoritos(a); traerProgreso(a); olvidarFavoritos(a); olvidarProgreso(a)
        }
        ponerModo(Modo(perfil = a, ninos = ninos))
    }
    @Query("UPDATE Categoria SET nino=:si WHERE cuenta=:cuenta AND tipo=:tipo AND cat=:cat") suspend fun marcarNinoCat(cuenta: Long, tipo: String, cat: String, si: Boolean)
    @Transaction suspend fun marcarNino(c: Categoria, si: Boolean) { ponerBloqueo(Bloqueo(c.cuenta, NINOS + c.tipo, c.cat, si)); marcarNinoCat(c.cuenta, c.tipo, c.cat, si) }

    // La sincronización escribe en la cuenta "-id" y al terminar la cambia de golpe:
    // si algo falla a mitad, la lista anterior queda intacta.
    @Query("DELETE FROM Categoria WHERE cuenta=:c AND tipo=:tipo") suspend fun borrarCats(c: Long, tipo: String)
    @Query("DELETE FROM Item WHERE cuenta=:c AND tipo=:tipo") suspend fun borrarItems(c: Long, tipo: String)
    @Query("DELETE FROM Episodio WHERE cuenta=:c") suspend fun borrarEpisodios(c: Long)
    @Query("UPDATE Categoria SET cuenta=:c WHERE cuenta=-:c AND tipo=:tipo") suspend fun pasarCats(c: Long, tipo: String)
    @Query("UPDATE Item SET cuenta=:c WHERE cuenta=-:c AND tipo=:tipo") suspend fun pasarItems(c: Long, tipo: String)
    @Query("UPDATE Episodio SET cuenta=:c WHERE cuenta=-:c") suspend fun pasarEpisodios(c: Long)

    @Transaction suspend fun publicar(c: Long, tipo: String) {
        borrarCats(c, tipo); borrarItems(c, tipo); pasarCats(c, tipo); pasarItems(c, tipo)
        if (tipo == Tipo.SERIE) { borrarEpisodios(c); pasarEpisodios(c) }
    }
    @Transaction suspend fun vaciar(c: Long) {
        for (t in listOf(Tipo.VIVO, Tipo.PELI, Tipo.SERIE)) { borrarCats(c, t); borrarItems(c, t) }
        borrarEpisodios(c)
    }
    @Query("DELETE FROM Favorito WHERE cuenta=:c") suspend fun borrarFavoritos(c: Long)
    @Query("DELETE FROM Bloqueo WHERE cuenta=:c") suspend fun borrarBloqueos(c: Long)
    @Query("DELETE FROM Cuenta WHERE id=:c") suspend fun borrarFilaCuenta(c: Long)
    @Transaction suspend fun borrarCuenta(c: Long) {
        vaciar(c); vaciar(-c); borrarHistorial(c); borrarFavoritos(c); borrarBloqueos(c); olvidarFavoritosDe(c); olvidarProgresoDe(c); borrarFilaCuenta(c)
    }
}

@Database(
    entities = [Cuenta::class, Categoria::class, Bloqueo::class, Item::class, Episodio::class, Favorito::class, Progreso::class, Modo::class, FavoritoPerfil::class, ProgresoPerfil::class],
    version = 6, exportSchema = false,
)
abstract class Base : RoomDatabase() {
    abstract fun datos(): Datos

    companion object {
        fun crear(c: Context) = Room.databaseBuilder(c, Base::class.java, "boristream.db").addMigrations(object : androidx.room.migration.Migration(1, 2) {
            override fun migrate(db: androidx.sqlite.db.SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE Cuenta ADD COLUMN region TEXT NOT NULL DEFAULT ''")
                db.execSQL("ALTER TABLE Cuenta ADD COLUMN origen TEXT NOT NULL DEFAULT ''")
                db.execSQL("ALTER TABLE Cuenta ADD COLUMN orden INTEGER NOT NULL DEFAULT 0")
            }
        }, object : androidx.room.migration.Migration(2, 3) {
            override fun migrate(db: androidx.sqlite.db.SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE Cuenta ADD COLUMN cats TEXT NOT NULL DEFAULT ''")
                db.execSQL("ALTER TABLE Categoria ADD COLUMN oculta INTEGER NOT NULL DEFAULT 0")
                db.execSQL("ALTER TABLE Categoria ADD COLUMN alias TEXT NOT NULL DEFAULT ''")
                db.execSQL("ALTER TABLE Categoria ADD COLUMN lugar INTEGER NOT NULL DEFAULT 1000000")
            }
        }, object : androidx.room.migration.Migration(3, 4) {
            override fun migrate(db: androidx.sqlite.db.SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE Categoria ADD COLUMN deporte INTEGER NOT NULL DEFAULT 0")
                db.execSQL("ALTER TABLE Item ADD COLUMN deporte TEXT NOT NULL DEFAULT ''")
                db.execSQL("CREATE INDEX IF NOT EXISTS index_Item_cuenta_tipo_deporte ON Item (cuenta, tipo, deporte)")
                // Se vuelven a cargar las listas para reconocer los deportes; mientras tanto sigue lo que había.
                db.execSQL("UPDATE Cuenta SET sincronizada=0")
            }
        }, object : androidx.room.migration.Migration(4, 5) {
            override fun migrate(db: androidx.sqlite.db.SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE Categoria ADD COLUMN seccion TEXT NOT NULL DEFAULT ''")
                // La versión anterior guardaba estos cambios sin entender las secciones: así se vuelven a aplicar.
                db.execSQL("UPDATE Cuenta SET cats=cats||' '")
            }
        }, object : androidx.room.migration.Migration(5, 6) {
            override fun migrate(db: androidx.sqlite.db.SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE Categoria ADD COLUMN nino INTEGER NOT NULL DEFAULT 0")
                db.execSQL("CREATE TABLE IF NOT EXISTS Modo (id INTEGER NOT NULL, perfil TEXT NOT NULL, ninos INTEGER NOT NULL, PRIMARY KEY(id))")
                db.execSQL("CREATE TABLE IF NOT EXISTS FavoritoPerfil (perfil TEXT NOT NULL, cuenta INTEGER NOT NULL, tipo TEXT NOT NULL, ext TEXT NOT NULL, fecha INTEGER NOT NULL, PRIMARY KEY(perfil, cuenta, tipo, ext))")
                db.execSQL("CREATE TABLE IF NOT EXISTS ProgresoPerfil (perfil TEXT NOT NULL, cuenta INTEGER NOT NULL, tipo TEXT NOT NULL, ext TEXT NOT NULL, nombre TEXT NOT NULL, logo TEXT NOT NULL, cat TEXT NOT NULL, serie TEXT NOT NULL, posicion INTEGER NOT NULL, duracion INTEGER NOT NULL, fecha INTEGER NOT NULL, PRIMARY KEY(perfil, cuenta, tipo, ext))")
                // Se vuelven a revisar las categorías, para marcar las de niños.
                db.execSQL("UPDATE Cuenta SET cats=cats||' '")
            }
        }).build()
    }
}
