import unittest

from generador_reutilizable import generar_respuesta_rutina


class TestGeneradorFitTrack(unittest.TestCase):

    # =====================================================
    # CONFIGURACION GENERAL
    # =====================================================

    EQUIPAMIENTO_COMPLETO = [
        "PESO_CORPORAL",
        "MANCUERNAS",
        "BARRA",
        "POLEA",
        "MAQUINA",
        "BANCO",
        "BANDA_ELASTICA",
        "BARRA_DOMINADAS",
        "CAJON_PLATAFORMA",
        "PLATAFORMA_ELEVACION",
        "PARALELAS",
        "BARRA_EZ",
        "BANCO_PREDICADOR",
    ]


    # =====================================================
    # 1. RUTINA COMPLETA
    # =====================================================

    def test_01_rutina_completa(self):

        respuesta = generar_respuesta_rutina(
            objetivo="HIPERTROFIA",
            nivel="PRINCIPIANTE",
            musculo="ESPALDA",
            tiempo=45,
            equipamiento_disponible=self.EQUIPAMIENTO_COMPLETO,
        )

        self.assertEqual(
            respuesta["estado"],
            "COMPLETA"
        )

        self.assertEqual(
            respuesta["cantidad_solicitada"],
            4
        )

        self.assertEqual(
            respuesta["cantidad_generada"],
            4
        )


    # =====================================================
    # 2. NORMALIZACION DE TEXTO
    # =====================================================

    def test_02_normalizacion(self):

        respuesta = generar_respuesta_rutina(
            objetivo="  hipertrofia  ",
            nivel="principiante",
            musculo="espalda",
            tiempo=45,
            equipamiento_disponible=[
                "mancuernas",
                "banco",
                "polea",
                "maquina",
            ],
        )

        self.assertEqual(
            respuesta["estado"],
            "COMPLETA"
        )


    # =====================================================
    # 3. RUTINA INCOMPLETA
    # =====================================================

    def test_03_rutina_incompleta(self):

        respuesta = generar_respuesta_rutina(
            objetivo="HIPERTROFIA",
            nivel="PRINCIPIANTE",
            musculo="ABDOMINALES",
            tiempo=30,
            equipamiento_disponible=[],
        )

        self.assertEqual(
            respuesta["estado"],
            "INCOMPLETA"
        )

        self.assertEqual(
            respuesta["cantidad_solicitada"],
            3
        )

        self.assertEqual(
            respuesta["cantidad_generada"],
            2
        )


    # =====================================================
    # 4. SIN CANDIDATOS
    # =====================================================

    def test_04_sin_candidatos(self):

        respuesta = generar_respuesta_rutina(
            objetivo="HIPERTROFIA",
            nivel="PRINCIPIANTE",
            musculo="ESPALDA",
            tiempo=45,
            equipamiento_disponible=[],
        )

        self.assertEqual(
            respuesta["estado"],
            "SIN_CANDIDATOS"
        )

        self.assertEqual(
            respuesta["cantidad_generada"],
            0
        )


    # =====================================================
    # 5. NO UTILIZAR PRIORIDAD BAJA
    # =====================================================

    def test_05_no_incluir_baja(self):

        respuesta = generar_respuesta_rutina(
            objetivo="HIPERTROFIA",
            nivel="PRINCIPIANTE",
            musculo="ABDOMINALES",
            tiempo=30,
            equipamiento_disponible=[],
        )

        rutina = respuesta["rutina"]

        if not rutina.empty:

            prioridades = set(
                rutina[
                    "PRIORIDAD_PREDICHA"
                ].tolist()
            )

            self.assertNotIn(
                "BAJA",
                prioridades
            )


    # =====================================================
    # 6. NO REPETIR EJERCICIOS
    # =====================================================

    def test_06_no_duplicar_ejercicios(self):

        respuesta = generar_respuesta_rutina(
            objetivo="HIPERTROFIA",
            nivel="PRINCIPIANTE",
            musculo="ESPALDA",
            tiempo=45,
            equipamiento_disponible=self.EQUIPAMIENTO_COMPLETO,
        )

        rutina = respuesta["rutina"]

        ids = rutina[
            "ID_EJERCICIO"
        ].tolist()

        self.assertEqual(
            len(ids),
            len(set(ids))
        )


    # =====================================================
    # 7. OBJETIVO INVALIDO
    # =====================================================

    def test_07_objetivo_invalido(self):

        with self.assertRaises(
            ValueError
        ):

            generar_respuesta_rutina(
                objetivo="BAJAR_PESO",
                nivel="PRINCIPIANTE",
                musculo="ESPALDA",
                tiempo=45,
                equipamiento_disponible=[],
            )


    # =====================================================
    # 8. NIVEL INVALIDO
    # =====================================================

    def test_08_nivel_invalido(self):

        with self.assertRaises(
            ValueError
        ):

            generar_respuesta_rutina(
                objetivo="HIPERTROFIA",
                nivel="EXPERTO",
                musculo="ESPALDA",
                tiempo=45,
                equipamiento_disponible=[],
            )


    # =====================================================
    # 9. MUSCULO INVALIDO
    # =====================================================

    def test_09_musculo_invalido(self):

        with self.assertRaises(
            ValueError
        ):

            generar_respuesta_rutina(
                objetivo="HIPERTROFIA",
                nivel="PRINCIPIANTE",
                musculo="BRAZOS",
                tiempo=45,
                equipamiento_disponible=[],
            )


    # =====================================================
    # 10. TIEMPO INVALIDO
    # =====================================================

    def test_10_tiempo_invalido(self):

        with self.assertRaises(
            ValueError
        ):

            generar_respuesta_rutina(
                objetivo="HIPERTROFIA",
                nivel="PRINCIPIANTE",
                musculo="ESPALDA",
                tiempo=37,
                equipamiento_disponible=[],
            )


    # =====================================================
    # 11. EQUIPAMIENTO INVALIDO
    # =====================================================

    def test_11_equipamiento_invalido(self):

        with self.assertRaises(
            ValueError
        ):

            generar_respuesta_rutina(
                objetivo="HIPERTROFIA",
                nivel="PRINCIPIANTE",
                musculo="ESPALDA",
                tiempo=45,
                equipamiento_disponible=[
                    "NAVE_ESPACIAL"
                ],
            )


    # =====================================================
    # 12. PESO CORPORAL AUTOMATICO
    # =====================================================

    def test_12_peso_corporal_automatico(self):

        respuesta = generar_respuesta_rutina(
            objetivo="HIPERTROFIA",
            nivel="PRINCIPIANTE",
            musculo="ABDOMINALES",
            tiempo=30,
            equipamiento_disponible=[],
        )

        rutina = respuesta["rutina"]

        self.assertFalse(
            rutina.empty
        )

        ids = set(
            rutina[
                "ID_EJERCICIO"
            ].tolist()
        )

        self.assertIn(
            "E096",
            ids
        )

        self.assertIn(
            "E099",
            ids
        )


# =========================================================
# EJECUTAR PRUEBAS
# =========================================================

if __name__ == "__main__":

    unittest.main(
        verbosity=2
    )