plugins { application }

dependencies {
    implementation(project(":measurement"))
}

application { mainClass.set("br.com.gavision.afericao.lab.PupilLabKt") }
