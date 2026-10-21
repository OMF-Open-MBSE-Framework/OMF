package com.samares_engineering.omf.omf_gradle_plugin

class OmfGradleUtils {
    static generateInternalAndResourceVersion(String humanVersion) {
        int majorInt, minorInt, patchInt
        try {
            def (_,major,minor,patch) = (humanVersion =~ /^(\d+)\.(\d{1,2})\.(\d{1,2}).*$/)[0]
            majorInt = major.isInteger() ? major as Integer : 0
            minorInt = minor.isInteger() ? minor as Integer : 0
            patchInt = patch.isInteger() ? patch as Integer : 0
        } catch (any) {
            throw new Exception("Bad version nomenclature: $humanVersion", any);
        }

        int internalInt = majorInt*10000 + minorInt*100 + patchInt
        int resourceInt = majorInt*100000 + minorInt*1000 + patchInt*10

        return [internalInt.toString(), resourceInt.toString()]
    }

    /**
     * Version d'outil du build, telle que les {@code plugin.xml} Nomagic l'écrivent
     * ({@code version="2026x Refresh1"}). Les suffixes produit {@code _MSOSA} et {@code _CSM}
     * ne changent pas cette chaîne.
     */
    static String resourceManagerToolVersion(String mdVersionShort) {
        if (!mdVersionShort?.trim() || mdVersionShort == 'local') {
            throw new IllegalArgumentException(
                    "mdVersionShort='$mdVersionShort' has no resource-manager version. " +
                            "Use a version such as 2026x_Refresh1_MSOSA."
            )
        }
        return mdVersionShort
                .replaceFirst(/_(MSOSA|CSM)$/, '')
                .replace('_R1', ' Refresh1')
                .replace('_R2', ' Refresh2')
                .replace('_RF1', ' Refresh1')
                .replace('_', ' ')
    }

    /**
     * Lignes {@code compatibleResources}, ordre d'attributs des descripteurs Nomagic
     * ({@code version} puis {@code compatible}).
     * {@code minVersion} (propriété Gradle) est le plancher {@code mdVersionMin} : une ligne
     * {@code compatible="true"} en plus de la version d'outil quand les deux diffèrent.
     */
    static String compatibleResourceLines(String toolVersion, String minVersion) {
        def products = [
                'MagicDraw',
                'Cameo Systems Modeler',
                'Magic Systems of Systems Architect',
                'Magic Cyber Systems Engineer',
        ]
        def accepted = []
        if (minVersion?.trim() && minVersion.trim() != toolVersion) {
            accepted << minVersion.trim()
        }
        accepted << toolVersion
        products.collectMany { name ->
            accepted.collect { version ->
                "        <resource name=\"${name}\" version=\"${version}\" compatible=\"true\"/>"
            }
        }.join(System.lineSeparator())
    }
}
