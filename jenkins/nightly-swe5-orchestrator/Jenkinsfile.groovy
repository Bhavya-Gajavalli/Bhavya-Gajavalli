// SWE5 orchestrator pipeline (POC).
//
// Chains three existing Jenkins jobs to run SWE5 hardware tests for a given
// release branch, per Pradeep's spec:
//   1. Trigger SWE5 test
//   2. TestVector and CCR are optional, disabled by default
//   3. If TestVector is enabled, it runs first (Primary blade only) and
//      gates whether SWE5 proceeds
//   4. SWE5 always runs against all 5 blades
//   5. CCR, if enabled, runs after SWE5 with flashing disabled (boards are
//      already flashed by SWE5)
//
// Everything not listed as a parameter here (timeouts, recipients, Conan
// refs, tb_token, THRESHOLD_PASS_PERCENTAGE, etc.) is intentionally left to
// each downstream job's own defaults.
//
// Lives in Nightly/TESTJOB/SWE5 alongside the jobs it calls:
//   - Nightly/TESTJOB/SWE5/MPCI_TEST_VECTOR_CHECK
//   - Nightly/MPCI_SWE5_RELEASE_TEST
//   - Nightly/TESTJOB/SWE5/CCR_METRICS
pipeline {
    agent any
    parameters {
        string(name: 'RELEASE_BRANCH', defaultValue: '', description: 'e.g. release/PI26.2_SWE5_Test')
        string(name: 'SWVERSION', defaultValue: '', description: 'e.g. PI26.2_BF4')
        booleanParam(name: 'ENABLE_CCR', defaultValue: false, description: 'Run CCR after SWE5, by default disabled')
        booleanParam(name: 'ENABLE_TESTVECTOR', defaultValue: false, description: 'Run TestVector before SWE5, by default disabled')
    }
    stages {
        stage('TestVector Flow') {
            when { expression { params.ENABLE_TESTVECTOR } }
            steps {
                script {
                    def tvBuild = build job: 'Nightly/TESTJOB/SWE5/MPCI_TEST_VECTOR_CHECK',
                        propagate: false,
                        parameters: [
                            string(name: 'SWVERSION', value: params.SWVERSION),
                            text(name: 'SWE6_TESTING_CONFIG', value:
                                "DrvPriBlade,envc,MPCI_BGSW_DrvPrimBlde_RTB17,mpci_envc_driving_blade_pri,${params.RELEASE_BRANCH},true"
                            )
                        ]
                    env.TV_PASSED = (tvBuild.getResult() == 'SUCCESS').toString()
                }
            }
        }
        stage('Initiate SWE5') {
            when {
                expression { !params.ENABLE_TESTVECTOR || env.TV_PASSED == 'true' }
            }
            steps {
                build job: 'Nightly/MPCI_SWE5_RELEASE_TEST', parameters: [
                    string(name: 'SWVERSION', value: params.SWVERSION),
                    text(name: 'SWE5_TESTING_CONFIG', value:
                        "PowerBlade,enva,MPCI_BGSW_PowerBlde_RTB10,mpci_enva_power_blade,${params.RELEASE_BRANCH},true\n" +
                        "DrvPriBlade,envc,MPCI_BGSW_DrvPrimBlde_RTB11,mpci_envc_driving_blade_pri,${params.RELEASE_BRANCH},true\n" +
                        "DrvSecBlade,envc,MPCI_BGSW_DrvSecBlde_RTB40,mpci_envc_driving_blade_sec,${params.RELEASE_BRANCH},true\n" +
                        "MainBlade,envb,MPCI_BGSW_MainSecBlde_RTB29,mpci_envb_main_blade,${params.RELEASE_BRANCH},true\n" +
                        "SecurityBlade,envb,MPCI_BGSW_MainSecBlde_RTB29,mpci_envb_security_blade,${params.RELEASE_BRANCH},true"
                    )
                ]
            }
        }
        stage('Run CCR') {
            when { expression { params.ENABLE_CCR } }
            steps {
                build job: 'Nightly/TESTJOB/SWE5/CCR_METRICS', parameters: [
                    string(name: 'SWVERSION', value: params.SWVERSION),
                    booleanParam(name: 'ENABLE_FLASHING', value: false)
                ]
            }
        }
    }
}
