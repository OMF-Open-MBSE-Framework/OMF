package com.samares_engineering.omf.omf_gradle_plugin

import spock.lang.Specification

class OmfGradleUtilsTest extends Specification {

    def "resource manager version follows mdVersionShort"() {
        expect:
        OmfGradleUtils.resourceManagerToolVersion(shortName) == human

        where:
        shortName              | human
        '2021x_R1'             | '2021x Refresh1'
        '2021x_R2'             | '2021x Refresh2'
        '2022x_Refresh2'       | '2022x Refresh2'
        '2024x'                | '2024x'
        '2026x_Refresh1'       | '2026x Refresh1'
        '2026x_Refresh1_MSOSA' | '2026x Refresh1'
        '2026x_Refresh1_CSM'   | '2026x Refresh1'
    }

    def "compatible lines keep the tool version and add minVersion when it differs"() {
        when:
        def lines = OmfGradleUtils.compatibleResourceLines('2026x Refresh1', '2026x').readLines()

        then:
        lines == [
                '        <resource name="MagicDraw" version="2026x" compatible="true"/>',
                '        <resource name="MagicDraw" version="2026x Refresh1" compatible="true"/>',
                '        <resource name="Cameo Systems Modeler" version="2026x" compatible="true"/>',
                '        <resource name="Cameo Systems Modeler" version="2026x Refresh1" compatible="true"/>',
                '        <resource name="Magic Systems of Systems Architect" version="2026x" compatible="true"/>',
                '        <resource name="Magic Systems of Systems Architect" version="2026x Refresh1" compatible="true"/>',
                '        <resource name="Magic Cyber Systems Engineer" version="2026x" compatible="true"/>',
                '        <resource name="Magic Cyber Systems Engineer" version="2026x Refresh1" compatible="true"/>',
        ]
    }
}
